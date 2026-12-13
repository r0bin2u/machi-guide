package com.machiguide.controller;

import cn.hutool.core.bean.BeanUtil;
import com.machiguide.dto.LoginFormDTO;
import com.machiguide.dto.Result;
import com.machiguide.dto.UserDTO;
import com.machiguide.entity.User;
import com.machiguide.entity.UserInfo;
import com.machiguide.service.IUserInfoService;
import com.machiguide.service.IUserService;
import com.machiguide.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;

@Slf4j
@RestController
@RequestMapping("/user")
public class UserController {

    @Resource
    private IUserService userService;

    @Resource
    private IUserInfoService userInfoService;

    /**
     * Send mobile verification code
     */
    @PostMapping("code")
    public Result sendCode(@RequestParam("phone") String phone) {
        // Send an SMS verification code and save it.
        return userService.sendCode(phone);
    }

    /**
     * login
     * @param loginForm Login params, including phone number and verification code; or phone number and password.
     */
    @PostMapping("/login")
    public Result login(@RequestBody LoginFormDTO loginForm){
        return userService.login(loginForm);
    }

    /**
     * logout
     * @return none
     */
    @PostMapping("/logout")
    public Result logout(HttpServletRequest request){
        String token = request.getHeader("authorization");
         return userService.logout(token);
    }

    /**
     * Get the currently logged-in user and return it.
     * @return
     */
    @GetMapping("/me")
    public Result me(){
        UserDTO user = UserHolder.getUser();
        return Result.ok(user);
    }

    @GetMapping("/info/{id}")
    public Result info(@PathVariable("id") Long userId){
        UserInfo info = userInfoService.getById(userId);
        if (info == null) {
            return Result.ok();
        }
        info.setCreateTime(null);
        info.setUpdateTime(null);

        return Result.ok(info);
    }

    @GetMapping("/{id}")
    public Result queryUserById(@PathVariable("id") Long userId){
        User user = userService.getById(userId);
        if (user == null) {
            return Result.ok();
        }
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        return Result.ok(userDTO);
    }

    @PostMapping("/sign")
    public Result sign() {
        return userService.sign();
    }

    @GetMapping("/sign/count")
    public Result signCount() {
        return userService.signCount();
    }

}
