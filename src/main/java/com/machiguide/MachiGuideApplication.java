package com.machiguide;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

@EnableAspectJAutoProxy(exposeProxy = true)
@MapperScan("com.machiguide.mapper")
@SpringBootApplication
public class MachiGuideApplication {

    public static void main(String[] args) {
        SpringApplication.run(MachiGuideApplication.class, args);
    }

}
