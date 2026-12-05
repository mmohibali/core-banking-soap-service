package dev.mmohibali.corebanking.config;

import dev.mmohibali.corebanking.exception.BankingSoapFaultExceptionResolver;
import dev.mmohibali.corebanking.exception.CoreBankingException;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.config.annotation.EnableWs;
import org.springframework.ws.config.annotation.WsConfigurerAdapter;
import org.springframework.ws.server.EndpointInterceptor;
import org.springframework.ws.soap.server.endpoint.SoapFaultDefinition;
import org.springframework.ws.soap.server.endpoint.interceptor.PayloadValidatingInterceptor;
import org.springframework.ws.transport.http.MessageDispatcherServlet;
import org.springframework.ws.wsdl.wsdl11.DefaultWsdl11Definition;
import org.springframework.xml.xsd.SimpleXsdSchema;
import org.springframework.xml.xsd.XsdSchema;

import java.util.List;
import java.util.Properties;

@EnableWs
@Configuration
public class WebServiceConfig extends WsConfigurerAdapter {

    public static final String NAMESPACE_URI = "http://mmohibali.dev/soa/corebanking/v1";

    @Bean
    public ServletRegistrationBean<MessageDispatcherServlet> messageDispatcherServlet(ApplicationContext context) {
        MessageDispatcherServlet servlet = new MessageDispatcherServlet();
        servlet.setApplicationContext(context);
        servlet.setTransformWsdlLocations(true);
        return new ServletRegistrationBean<>(servlet, "/ws/*");
    }

    @Bean(name = "core-banking")
    public DefaultWsdl11Definition defaultWsdl11Definition(XsdSchema coreBankingSchema) {
        DefaultWsdl11Definition wsdl = new DefaultWsdl11Definition();
        wsdl.setPortTypeName("CoreBankingPort");
        wsdl.setLocationUri("/ws");
        wsdl.setTargetNamespace(NAMESPACE_URI);
        wsdl.setSchema(coreBankingSchema);
        return wsdl;
    }

    @Bean
    public XsdSchema coreBankingSchema() {
        return new SimpleXsdSchema(new ClassPathResource("xsd/core-banking.xsd"));
    }

    @Override
    public void addInterceptors(List<EndpointInterceptor> interceptors) {
        PayloadValidatingInterceptor validatingInterceptor = new PayloadValidatingInterceptor();
        validatingInterceptor.setValidateRequest(true);
        validatingInterceptor.setValidateResponse(true);
        validatingInterceptor.setXsdSchema(coreBankingSchema());
        interceptors.add(validatingInterceptor);
    }

    @Bean
    public BankingSoapFaultExceptionResolver exceptionResolver() {
        BankingSoapFaultExceptionResolver resolver = new BankingSoapFaultExceptionResolver();

        SoapFaultDefinition defaultFault = new SoapFaultDefinition();
        defaultFault.setFaultCode(SoapFaultDefinition.SERVER);
        resolver.setDefaultFault(defaultFault);

        Properties errorMappings = new Properties();
        errorMappings.setProperty(CoreBankingException.class.getName(), SoapFaultDefinition.CLIENT.toString());
        resolver.setExceptionMappings(errorMappings);
        resolver.setOrder(1);

        return resolver;
    }
}