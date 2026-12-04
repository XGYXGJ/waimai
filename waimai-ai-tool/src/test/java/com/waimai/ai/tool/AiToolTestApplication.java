package com.waimai.ai.tool;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.waimai.ai.tool.gateway.AddressGateway;
import com.waimai.ai.tool.gateway.MerchantGateway;
import com.waimai.ai.tool.gateway.OrderGateway;
import com.waimai.ai.tool.gateway.PaymentGateway;
import com.waimai.ai.tool.gateway.RiderGateway;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 测试专用启动类
 * <p>waimai-ai-tool 是库模块，没有 main class，@SpringBootTest 需要一个 @SpringBootConfiguration 才能启动容器。
 * 排除数据源与 MyBatis-Plus 自动配置；ToolCallLogMapper 由测试类 @MockBean 提供，
 * 业务 Gateway 由 Mockito mock 提供（真实实现在 waimai-server 的 com.waimai.gateway 包）。
 */
@SpringBootApplication(exclude = {
        DataSourceAutoConfiguration.class,
        MybatisPlusAutoConfiguration.class
})
public class AiToolTestApplication {

    @Bean @Primary AddressGateway addressGateway() { return Mockito.mock(AddressGateway.class); }
    @Bean @Primary MerchantGateway merchantGateway() { return Mockito.mock(MerchantGateway.class); }
    @Bean @Primary OrderGateway orderGateway() { return Mockito.mock(OrderGateway.class); }
    @Bean @Primary PaymentGateway paymentGateway() { return Mockito.mock(PaymentGateway.class); }
    @Bean @Primary RiderGateway riderGateway() { return Mockito.mock(RiderGateway.class); }
}
