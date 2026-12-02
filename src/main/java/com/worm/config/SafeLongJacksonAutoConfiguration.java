package com.worm.config;

import com.worm.serializer.SafeLongSerializer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.module.SimpleModule;

/**
 * 全局 SafeLong 自动配置类
 * <p>
 * 为什么：Spring Boot 4 默认 Jackson 3（tools.jackson）序列化 Long 时，雪花 ID（19 位）超出 JS Number 安全整数 2^53-1，
 *        直接输出 JSON number 会让前端在解析时丢精度，导致编辑 / 删除等回传 id 失真；而分页元信息等小数值又必须保持 number。
 *        该序列化器下沉到 result-spring-boot-starter，可让所有引入本 starter 的服务（iam / pay / spider 等）一次接入、
 *        全局生效，避免每个服务重复实现（如 desktop 先例的本地定制器）。
 * <p>
 * 干什么：以 Spring Boot 4 风格的 @AutoConfiguration 注册 JsonMapperBuilderCustomizer，
 *        在 JsonMapper 构建阶段挂载 SafeLongSerializer，对 Long.class 与原始 long 同时生效；
 *        消费方可通过 worm.result.enable-safe-long=false 关闭。
 *
 * @author ywb
 */
// 为什么：Spring Boot 4 要求自动配置走 @AutoConfiguration（由 AutoConfiguration.imports 加载），@Configuration 不会被自动装配机制识别 —— 干什么：声明为自动配置类
@AutoConfiguration
// 为什么：类路径上没有 Jackson 3（未引入 web/jackson starter 的纯工具场景）时，该定制器类型不存在会导致类加载失败 —— 干什么：仅在 JsonMapperBuilderCustomizer 可解析时装配
@ConditionalOnClass(JsonMapperBuilderCustomizer.class)
// 为什么：全局 Long 转字符串会改变所有接口的出参形态，需保留消费方按需关闭的开关，且默认开启以默认保障精度安全 —— 干什么：读取 worm.result.enable-safe-long，缺失时视为 true
@ConditionalOnProperty(prefix = "worm.result", name = "enable-safe-long", havingValue = "true", matchIfMissing = true)
public class SafeLongJacksonAutoConfiguration {

    /**
     * 注册全局 SafeLong 序列化定制器
     * <p>
     * 为什么：Jackson 3 的 JsonMapper 由 Spring Boot 构建，直接改已建好的 ObjectMapper 会与其配置顺序竞争；
     *        官方提供的构建阶段定制器是唯一稳定的介入点。
     * 干什么：返回定制器，向构建器注册仅处理 Long 的安全序列化模块。
     *
     * @return JsonMapper 构建阶段定制器
     */
    @Bean // Spring 注解，标识这是一个 Bean 定义方法
    public JsonMapperBuilderCustomizer safeLongJsonMapperBuilderCustomizer() {
        // 为什么：在 JsonMapper 构建阶段注册模块，可确保定制器参与 Spring Boot 的全局 ObjectMapper 装配 —— 干什么：返回 Lambda 形式的定制器
        return builder -> {
            // 为什么：新建独立模块集中管理 Long 序列化策略，避免影响其他类型的默认行为 —— 干什么：创建模块实例
            SimpleModule safeLongModule = new SimpleModule();
            // 为什么：包装类型 Long（如实体 id 字段）需要转字符串防止前端精度丢失 —— 干什么：为 Long.class 注册 SafeLongSerializer
            safeLongModule.addSerializer(Long.class, new SafeLongSerializer());
            // 为什么：原始类型 long（如 DTO 中的 long 字段）走独立序列化键，漏注册会导致同类字段精度丢失 —— 干什么：为 Long.TYPE 注册 SafeLongSerializer
            safeLongModule.addSerializer(Long.TYPE, new SafeLongSerializer());
            // 为什么：模块必须挂到构建器才会进入最终 JsonMapper，否则序列化器不生效 —— 干什么：将模块注册到 JsonMapper.Builder
            builder.addModule(safeLongModule);
        };
    }
}
