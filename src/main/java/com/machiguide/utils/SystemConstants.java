package com.machiguide.utils;

import java.io.File;

public class SystemConstants {
    // Where uploaded images are saved (the frontend imgs folder served by nginx); override with the IMAGE_UPLOAD_DIR environment variable
    public static final String IMAGE_UPLOAD_DIR = new File(System.getenv().getOrDefault("IMAGE_UPLOAD_DIR", "frontend/imgs")).getAbsolutePath();
    public static final String USER_NICK_NAME_PREFIX = "user_";
    public static final int DEFAULT_PAGE_SIZE = 5;
    public static final int MAX_PAGE_SIZE = 10;
}
