package com.ruoyi.hotel.platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 酒店平台 platform 服务启动类
 */
@SpringBootApplication
@EnableScheduling
public class HotelPlatformApplication
{
    public static void main(String[] args)
    {
        SpringApplication.run(HotelPlatformApplication.class, args);
    }
}
