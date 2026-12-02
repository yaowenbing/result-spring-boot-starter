package com.worm.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SafeLongJacksonAutoConfiguration 自动装配测试。
 *
 * 为什么：全局 Long 转字符串会影响所有接口出参形态，开关语义（matchIfMissing）与定制器实际效果
 *        都必须可验证，避免升级 Spring Boot 后静默失效 —— 干什么：以 ApplicationContextRunner 验证开关与序列化行为
 */
class SafeLongJacksonAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SafeLongJacksonAutoConfiguration.class));

    @Test
    @DisplayName("默认：SafeLong 定制器 Bean 已注册")
    void customizerRegisteredByDefault() {
        contextRunner.run(context ->
                assertThat(context).hasSingleBean(JsonMapperBuilderCustomizer.class));
    }

    @Test
    @DisplayName("enable-safe-long=false：定制器缺席")
    void customizerDisabledByProperty() {
        contextRunner.withPropertyValues("worm.result.enable-safe-long=false").run(context ->
                assertThat(context).doesNotHaveBean(JsonMapperBuilderCustomizer.class));
    }

    @Test
    @DisplayName("enable-safe-long=true：定制器显式开启")
    void customizerEnabledByExplicitProperty() {
        contextRunner.withPropertyValues("worm.result.enable-safe-long=true").run(context ->
                assertThat(context).hasSingleBean(JsonMapperBuilderCustomizer.class));
    }

    @Test
    @DisplayName("定制器生效：超出 JS 安全整数的 Long 序列化为字符串，安全范围内保持数字")
    void customizerSerializesLargeLongAsString() {
        contextRunner.run(context -> {
            JsonMapperBuilderCustomizer customizer = context.getBean(JsonMapperBuilderCustomizer.class);
            JsonMapper.Builder builder = JsonMapper.builder();
            customizer.customize(builder);
            JsonMapper jsonMapper = builder.build();

            // 为什么：2^53 = 9007199254740992，超过 JS Number.MAX_SAFE_INTEGER 必须转字符串防精度丢失 —— 干什么：断言大值输出带引号
            assertThat(jsonMapper.writeValueAsString(9007199254740993L)).isEqualTo("\"9007199254740993\"");
            // 为什么：分页等小数值需保持 JSON number，否则前端组件类型校验失败 —— 干什么：断言安全范围内仍输出数字
            assertThat(jsonMapper.writeValueAsString(42L)).isEqualTo("42");
        });
    }
}
