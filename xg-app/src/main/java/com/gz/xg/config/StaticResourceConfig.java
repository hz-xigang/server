package com.gz.xg.config;

import com.gz.xg.config.resource.StaticYmlConfig;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;


/**
 * @Description: 静态资源映射
 * @Author: ZhangWei
 * @Since: 2021/3/1 10:24
 * @Version: V1.0
 */
@Configuration
public class StaticResourceConfig implements WebMvcConfigurer {


    @Resource
    private StaticYmlConfig staticYmlConfig;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/static/**")
                .addResourceLocations("file:"+ staticYmlConfig.getBase());

        registry.addResourceHandler("/web/**")
                .addResourceLocations("file:"+ staticYmlConfig.getWeb());
    }

}
