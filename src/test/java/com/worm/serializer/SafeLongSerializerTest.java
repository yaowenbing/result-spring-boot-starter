package com.worm.serializer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.ObjectWriteContext;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.io.StringWriter;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SafeLongSerializer 边界值测试。
 *
 * 为什么：JS Number.MAX_SAFE_INTEGER = 9007199254740991，雪花 ID 超出该范围后若仍以 JSON number 输出会在前端丢精度，
 *        而分页 total/pageNum 等小数值又必须保持 number —— 干什么：以 Jackson 3 JsonMapper 实测序列化文本，锁定边界两侧的 number/string 行为
 */
class SafeLongSerializerTest {

    private final JsonMapper mapper = JsonMapper.builder()
            .addModule(new SimpleModule().addSerializer(Long.class, new SafeLongSerializer()))
            .build();

    @Test
    @DisplayName("安全整数上限 9007199254740991 保持 JSON number")
    void maxSafeIntegerStaysNumber() {
        assertThat(serialize(9007199254740991L)).isEqualTo("9007199254740991");
    }

    @Test
    @DisplayName("超出上限的 9007199254740992 转为 JSON string")
    void aboveMaxSafeIntegerBecomesString() {
        assertThat(serialize(9007199254740992L)).isEqualTo("\"9007199254740992\"");
    }

    @Test
    @DisplayName("安全整数下限 -9007199254740991 保持 JSON number")
    void minSafeIntegerStaysNumber() {
        assertThat(serialize(-9007199254740991L)).isEqualTo("-9007199254740991");
    }

    @Test
    @DisplayName("超出下限的 -9007199254740992 转为 JSON string")
    void belowMinSafeIntegerBecomesString() {
        assertThat(serialize(-9007199254740992L)).isEqualTo("\"-9007199254740992\"");
    }

    @Test
    @DisplayName("null 值输出 JSON null")
    void nullValueWritesNull() {
        // 为什么：Jackson 的数组序列化器对 null 元素直接写 null，不调用元素 ValueSerializer，走数组路径无法覆盖 null 分支 —— 干什么：直接调用 serialize(null, ...) 断言真实 null 分支输出
        StringWriter out = new StringWriter();
        try (JsonGenerator gen = JsonFactory.builder().build().createGenerator(ObjectWriteContext.empty(), out)) {
            // 为什么：序列化器 null 分支只调用 gen.writeNull()，不读取 SerializationContext —— 干什么：传入 null 上下文直接驱动序列化
            new SafeLongSerializer().serialize(null, gen, null);
        }
        assertThat(out.toString()).isEqualTo("null");
    }

    @Test
    @DisplayName("集合内混排：各元素按自身范围独立选择 number/string")
    void mixedCollectionKeepsPerElementDecision() {
        List<Long> values = Arrays.asList(1L, 9007199254740992L, null, -9007199254740992L);

        // 为什么：集合内容序列化走的是同一 Long 序列化器，需确认类型注册在容器元素上同样生效 —— 干什么：整体比对 JSON 文本
        assertThat(mapper.writeValueAsString(values))
                .isEqualTo("[1,\"9007199254740992\",null,\"-9007199254740992\"]");
    }

    // 为什么：以单元素数组承载待测值，可同时覆盖 null 元素路径且避免构造额外 holder 类型 —— 干什么：返回该值的 JSON 文本
    private String serialize(Long value) {
        return mapper.writeValueAsString(new Long[]{value}).replaceAll("^\\[|\\]$", "");
    }
}
