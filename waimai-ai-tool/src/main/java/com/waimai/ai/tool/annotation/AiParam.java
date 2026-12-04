package com.waimai.ai.tool.annotation;

import java.lang.annotation.*;

/**
 * 工具参数声明，用于 {@link AiTool#params()}。
 * <p>同一份声明同时驱动两件事：
 * <ul>
 *   <li>生成 OpenAI Function Calling Schema 的 properties / required</li>
 *   <li>执行前的必填与类型校验（失败返回 INVALID_PARAMS，便于 LLM 自我纠错）</li>
 * </ul>
 */
@Target({})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AiParam {

    /** 参数名，对应 ToolRequest.args 中的 key */
    String name();

    /** JSON Schema 类型：string / integer / number / boolean / object */
    String type() default "string";

    /** 参数说明（LLM 据此决定传什么值） */
    String description();

    /** 是否必填 */
    boolean required() default false;
}
