package com.machiguide.controller;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import com.machiguide.dto.Result;
import com.machiguide.utils.RedisConstants;
import com.machiguide.utils.SystemConstants;
import com.machiguide.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.Resource;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@RestController
@RequestMapping("upload")
public class UploadController {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    // Uploads are served by Nginx from the same origin as the pages, so only plain image types
    // are allowed: an .html or .svg file could run scripts and read the user's token
    private static final Set<String> ALLOWED_IMAGE_SUFFIXES =
            new HashSet<>(Arrays.asList("jpg", "jpeg", "png", "gif", "webp"));

    @PostMapping("blog")
    public Result uploadImage(@RequestParam("file") MultipartFile image) {
        // Get the file extension from the original file name
        String suffix = StrUtil.subAfter(image.getOriginalFilename(), ".", true);
        if (StrUtil.isBlank(suffix) || !ALLOWED_IMAGE_SUFFIXES.contains(suffix.toLowerCase(Locale.ROOT))) {
            return Result.fail("Only JPG, PNG, GIF and WEBP images can be uploaded");
        }
        try {
            // Generate a new file name
            String fileName = createNewFileName(suffix.toLowerCase(Locale.ROOT));
            // Save the file
            image.transferTo(new File(SystemConstants.IMAGE_UPLOAD_DIR, fileName));
            // Remember the uploader, so only they can delete the image
            stringRedisTemplate.opsForValue().set(RedisConstants.UPLOAD_OWNER_KEY + fileName,
                    UserHolder.getUser().getId().toString(), RedisConstants.UPLOAD_OWNER_TTL, TimeUnit.DAYS);
            // Return the result
            log.debug("File uploaded successfully, {}", fileName);
            return Result.ok(fileName);
        } catch (IOException e) {
            throw new RuntimeException("File upload failed", e);
        }
    }

    @GetMapping("/blog/delete")
    public Result deleteBlogImg(@RequestParam("name") String filename) {
        // Only the uploader can delete an image, within a day of uploading it (while editing a post)
        String ownerKey = RedisConstants.UPLOAD_OWNER_KEY + filename;
        String ownerId = stringRedisTemplate.opsForValue().get(ownerKey);
        if (!UserHolder.getUser().getId().toString().equals(ownerId)) {
            return Result.fail("You can only delete images you uploaded in the last day");
        }
        File file = new File(SystemConstants.IMAGE_UPLOAD_DIR, filename);
        // Reject directories and names such as "../../x" that point outside the upload folder
        if (file.isDirectory() || !FileUtil.isSub(new File(SystemConstants.IMAGE_UPLOAD_DIR), file)) {
            return Result.fail("Invalid file name");
        }
        FileUtil.del(file);
        stringRedisTemplate.delete(ownerKey);
        return Result.ok();
    }

    private String createNewFileName(String suffix) {
        // Generate the directory
        String name = UUID.randomUUID().toString();
        int hash = name.hashCode();
        int d1 = hash & 0xF;
        int d2 = (hash >> 4) & 0xF;
        // Check whether the directory exists
        File dir = new File(SystemConstants.IMAGE_UPLOAD_DIR, StrUtil.format("/blogs/{}/{}", d1, d2));
        if (!dir.exists()) {
            dir.mkdirs();
        }
        // Generate the file name
        return StrUtil.format("/blogs/{}/{}/{}.{}", d1, d2, name, suffix);
    }
}
