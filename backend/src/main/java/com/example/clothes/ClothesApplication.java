package com.example.clothes;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.example.clothes.mapper")
public class ClothesApplication {
    public static void main(String[] args) {
        SpringApplication.run(ClothesApplication.class, args);
    }
}
