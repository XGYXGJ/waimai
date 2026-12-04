package com.waimai.ai.tool.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.waimai.ai.tool.entity.ToolCallLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 工具调用日志 Mapper
 */
@Mapper
public interface ToolCallLogMapper extends BaseMapper<ToolCallLog> {
}
