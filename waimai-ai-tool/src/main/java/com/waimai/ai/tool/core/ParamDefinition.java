package com.waimai.ai.tool.core;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 工具参数定义（由 {@code @AiParam} 解析而来）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ParamDefinition {

    private String name;

    /** JSON Schema 类型：string / integer / number / boolean / object */
    private String type;

    private String description;

    private boolean required;
}
