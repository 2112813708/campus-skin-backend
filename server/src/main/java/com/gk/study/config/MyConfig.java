package com.gk.study.config;

import com.gk.study.interceptor.AccessInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.File;

@Configuration
public class MyConfig implements WebMvcConfigurer {

    @Value("${File.uploadPath}")
    private String uploadPath;

    @Value("${app.cors.allowed-origin-patterns:http://localhost:[*],http://127.0.0.1:[*]}")
    private String[] allowedOriginPatterns;

    @Autowired
    private AccessInterceptor accessInterceptor;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns(allowedOriginPatterns)
                .allowCredentials(true)
                .allowedMethods("GET", "HEAD", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        //添加资源映射规则，默认的前缀是：http://localhost:port
        registry.addResourceHandler("/staticfiles/image/**")
                .addResourceLocations("file:" + uploadPath + File.separator + "image" + File.separator);
        registry.addResourceHandler("/staticfiles/avatar/**")
                .addResourceLocations("file:" + uploadPath + File.separator + "avatar" + File.separator);
        registry.addResourceHandler("/staticfiles/banner/**")
                .addResourceLocations("file:" + uploadPath + File.separator + "banner" + File.separator);
        registry.addResourceHandler("/staticfiles/technician/**")
                .addResourceLocations("file:" + uploadPath + File.separator + "technician" + File.separator);
        registry.addResourceHandler("/staticfiles/skin/**")
                .addResourceLocations("file:" + uploadPath + File.separator + "skin" + File.separator);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 自定义拦截器
        registry.addInterceptor(accessInterceptor);
    }
}
