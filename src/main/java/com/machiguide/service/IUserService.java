package com.machiguide.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.machiguide.dto.LoginFormDTO;
import com.machiguide.dto.Result;
import com.machiguide.entity.User;

import javax.servlet.http.HttpSession;

public interface IUserService extends IService<User> {

    Result sendCode(String phone);

    Result login(LoginFormDTO loginForm);

    Result logout(String token);

    Result sign();

    Result signCount();
}
