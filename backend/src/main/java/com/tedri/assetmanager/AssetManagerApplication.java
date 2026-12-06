package com.tedri.assetmanager;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.tedri.assetmanager.config.AppProperties;

@SpringBootApplication
@MapperScan("com.tedri.assetmanager.mapper")
@EnableConfigurationProperties(AppProperties.class)
public class AssetManagerApplication {
    public static void main(String[] args) {
        SpringApplication.run(AssetManagerApplication.class, args);
    }
}
