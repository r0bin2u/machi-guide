package com.machiguide.utils;

import cn.hutool.core.util.StrUtil;

/**
 */
public class RegexUtils {
    /**
     * Whether the phone number format is invalid
     * @param phone the phone number to validate
     * @return true: matches, false: does not match
     */
    public static boolean isPhoneInvalid(String phone){
        return mismatch(phone, RegexPatterns.PHONE_REGEX);
    }
    /**
     * Whether the email format is invalid
     * @param email the email to validate
     * @return true: matches, false: does not match
     */
    public static boolean isEmailInvalid(String email){
        return mismatch(email, RegexPatterns.EMAIL_REGEX);
    }

    /**
     * Whether the verification code format is invalid
     * @param code the verification code to validate
     * @return true: matches, false: does not match
     */
    public static boolean isCodeInvalid(String code){
        return mismatch(code, RegexPatterns.VERIFY_CODE_REGEX);
    }

    // Check whether the string does not match the regex
    private static boolean mismatch(String str, String regex){
        if (StrUtil.isBlank(str)) {
            return true;
        }
        return !str.matches(regex);
    }
}
