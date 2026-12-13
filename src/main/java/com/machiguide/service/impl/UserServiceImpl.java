package com.machiguide.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.lang.UUID;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.machiguide.dto.LoginFormDTO;
import com.machiguide.dto.Result;
import com.machiguide.dto.UserDTO;
import com.machiguide.entity.User;
import com.machiguide.mapper.UserMapper;
import com.machiguide.service.IUserService;
import com.machiguide.utils.RedisConstants;
import com.machiguide.utils.RegexUtils;
import com.machiguide.utils.SystemConstants;
import com.machiguide.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpSession;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * Service implementation class
 * </p>
 */
@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    // Wrong guesses allowed per verification code before the code is dropped
    private static final int MAX_CODE_ATTEMPTS = 5;

    @Override
    public Result sendCode(String phone) {
        // 1. verify phone number
        if (RegexUtils.isPhoneInvalid(phone)) {
            // 2. Return an error message if phone number is invalid
            return Result.fail("Invalid phone number format!");
        }
        // 3. Generate verification code if valid
        String code = RandomUtil.randomNumbers(6);
        // 4. Save verification code to Redis
        stringRedisTemplate.opsForValue().set(RedisConstants.LOGIN_CODE_KEY + phone, code, RedisConstants.LOGIN_CODE_TTL, TimeUnit.MINUTES);
        // A new code gets a fresh count of wrong guesses
        stringRedisTemplate.delete(RedisConstants.LOGIN_CODE_FAIL_KEY + phone);
        // 5. Send verification code
        log.debug("Successfully send code to user, code: {}", code);
        // return ok
        return Result.ok();
    }

    @Override
    public Result login(LoginFormDTO loginForm) {
        String phone = loginForm.getPhone();
        if (RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("Invalid phone number format!");
        }

        String codeKey = RedisConstants.LOGIN_CODE_KEY + phone;
        String failKey = RedisConstants.LOGIN_CODE_FAIL_KEY + phone;
        String cacheCode = stringRedisTemplate.opsForValue().get(codeKey);
        String code = loginForm.getCode();
        if (cacheCode == null || !cacheCode.equals(code)) {
            if (cacheCode != null) {
                // Count wrong guesses; after too many, drop the code so it cannot be brute-forced
                Long fails = stringRedisTemplate.opsForValue().increment(failKey);
                stringRedisTemplate.expire(failKey, RedisConstants.LOGIN_CODE_TTL, TimeUnit.MINUTES);
                if (fails != null && fails >= MAX_CODE_ATTEMPTS) {
                    stringRedisTemplate.delete(codeKey);
                    return Result.fail("Too many wrong attempts, please request a new code");
                }
            }
            return Result.fail("Wrong verification code!");
        }
        // The code is single-use: delete it once it has been used to log in
        stringRedisTemplate.delete(Arrays.asList(codeKey, failKey));

        // select * from tb_user where phone = ?
        User user = query().eq("phone", phone).one();

        if(user == null) {
            user = createUserWithPhone(phone);
        }

        String token = UUID.randomUUID().toString(true);
        // Convert the User object to a HashMap for storage
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        Map<String, Object> userMap = BeanUtil.beanToMap(userDTO, new HashMap<>(),
                CopyOptions.create()
                        .setIgnoreNullValue(true)
                        .setFieldValueEditor((fildName, fieldValue) -> fieldValue.toString()));
        String tokenKey = RedisConstants.LOGIN_USER_KEY + token;
        stringRedisTemplate.opsForHash().putAll(tokenKey, userMap);
        stringRedisTemplate.expire(tokenKey, RedisConstants.LOGIN_USER_TTL, TimeUnit.SECONDS);

        // Return the user token to the frontend, which stores it
        return Result.ok(token);
    }

    @Override
    public Result logout(String token) {
        if(StrUtil.isBlank(token)) {
            return Result.ok();
        }
        stringRedisTemplate.delete(RedisConstants.LOGIN_USER_KEY + token);
        return Result.ok();
    }

    @Override
    public Result sign() {
        // 1. Get current logged in user
        Long userId = UserHolder.getUser().getId();
        // 2. Get date
        LocalDateTime now = LocalDateTime.now();
        // 3. Concatenate key
        String key_suffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key = RedisConstants.USER_SIGN_KEY + userId + key_suffix;
        // 4. Find out what day of the month today is
        int dayOfMonth = now.getDayOfMonth();
        // 5. Write into Redis: SETBIT key offset 1
        stringRedisTemplate.opsForValue().setBit(key, dayOfMonth - 1, true);
        return Result.ok();
    }

    @Override
    public Result signCount() {
        // 1. Get current logged in user
        Long userId = UserHolder.getUser().getId();
        // 2. Get date
        LocalDateTime now = LocalDateTime.now();
        // 3. Concatenate key
        String key_suffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key = RedisConstants.USER_SIGN_KEY + userId + key_suffix;
        // 4. Find out what day of the month today is
        int dayOfMonth = now.getDayOfMonth();
        // 5. Retrieve all attendance records from the beginning of this month through today
        //    BITFIELD sign:5:202703 GET u14 0 // From 14th day to 1st day of this month
        List<Long> result = stringRedisTemplate.opsForValue().bitField(
                key, BitFieldSubCommands.create().
                        get(BitFieldSubCommands.BitFieldType.unsigned(dayOfMonth)).valueAt(0)
        );
        if (result == null || result.isEmpty()) {
            // No any check-in records
            return Result.ok();
        }
        Long num = result.get(0);   // Return a decimal number
        if (num == null || num == 0) {
            return Result.ok(0);
        }

        // 6. Iterate through the loop.
        int count = 0;
        while (true) {
            // 6.1 Perform a bitwise AND between the number and 1 to get its least significant bit (the lowest bit)
            // 6.2 Check whether this bit is 0
            if ((num & 1) == 0) {
                // 6.3 If bit is 0, it means the user has not checked in, stop.
                break;
            }else {
                // 6.4 If not 0, the user has checked in, counter + 1
                count++;
            }
            // 6.5 Shift the number one bit to the right, discard the last bit, and move on to the next bit
            num >>>= 1;
        }

        return Result.ok(count);
    }

    private User createUserWithPhone(String phone) {
        User user = new User();
        user.setPhone(phone);
        user.setNickName(SystemConstants.USER_NICK_NAME_PREFIX + RandomUtil.randomString(10));
        save(user);
        return user;
    }
}
