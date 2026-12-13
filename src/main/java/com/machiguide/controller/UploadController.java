package com.machiguide.controller;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import com.machiguide.dto.Result;
import com.machiguide.utils.SystemConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("upload")
public class UploadController {

    @PostMapping("blog")
    public Result uploadImage(@RequestParam("file") MultipartFile image) {
        try {
            // Get the original file name
            String originalFilename = image.getOriginalFilename();
            // Generate a new file name
            String fileName = createNewFileName(originalFilename);
            // Save the file
            image.transferTo(new File(SystemConstants.IMAGE_UPLOAD_DIR, fileName));
            // Return the result
            log.debug("File uploaded successfully, {}", fileName);
            return Result.ok(fileName);
        } catch (IOException e) {
            throw new RuntimeException("File upload failed", e);
        }
    }

    @GetMapping("/blog/delete")
    public Result deleteBlogImg(@RequestParam("name") String filename) {
        File file = new File(SystemConstants.IMAGE_UPLOAD_DIR, filename);
        // Reject directories and names such as "../../x" that point outside the upload folder
        if (file.isDirectory() || !FileUtil.isSub(new File(SystemConstants.IMAGE_UPLOAD_DIR), file)) {
            return Result.fail("Invalid file name");
        }
        FileUtil.del(file);
        return Result.ok();
    }

    private String createNewFileName(String originalFilename) {
        // Get the file extension
        String suffix = StrUtil.subAfter(originalFilename, ".", true);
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
