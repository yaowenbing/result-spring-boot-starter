package com.worm.serializer;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * 为什么：Spring Boot 4 默认 Jackson 3（tools.jackson）序列化 Long 时，小数值（如分页 total/pageNum/pageSize）可保持 JSON number，
 *        但雪花 Long ID（19 位，超过 JS Number 最大安全整数 2^53-1）直接转 number 会导致前端精度丢失；
 *        本类下沉到 result-spring-boot-starter 供所有引入该 starter 的服务（iam/pay/spider 等）全局复用，
 *        免去 desktop 先例（com.worm.desktop.hometown.core.config.SafeLongSerializer）那种逐服务本地实现的重复。
 *        干什么：仅对超出 JS 安全整数范围的 Long 序列化为字符串，其余保持 number，兼顾分页组件对数字类型的要求与 ID 精度安全。
 */
public class SafeLongSerializer extends ValueSerializer<Long> {

    // 为什么：JS Number.MAX_SAFE_INTEGER = 9007199254740991（即 2^53 - 1），超出该范围的整数在 JSON 解析时会丢精度 —— 干什么：定义安全整数上限
    private static final long JS_SAFE_INTEGER_MAX = 9007199254740991L;

    @Override
    public void serialize(Long value, JsonGenerator gen, SerializationContext ctxt) {
        // 为什么：null 值直接写 null，避免后续拆箱比较触发 NPE —— 干什么：处理 null
        if (value == null) {
            gen.writeNull();
            return;
        }
        // 为什么：超出 JS 安全整数范围才转字符串，避免前端精度丢失；安全范围内保持 number，满足 Element Plus 分页等组件对数字类型的校验 —— 干什么：按绝对值与上限比较选择序列化方式
        if (value > JS_SAFE_INTEGER_MAX || value < -JS_SAFE_INTEGER_MAX) {
            gen.writeString(value.toString());
        } else {
            gen.writeNumber(value);
        }
    }
}
