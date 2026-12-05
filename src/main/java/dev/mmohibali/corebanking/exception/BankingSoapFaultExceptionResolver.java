package dev.mmohibali.corebanking.exception;

import dev.mmohibali.corebanking.wsdl.BankingServiceFault;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.Marshaller;
import org.springframework.ws.soap.SoapFault;
import org.springframework.ws.soap.SoapFaultDetail;
import org.springframework.ws.soap.server.endpoint.SoapFaultMappingExceptionResolver;

import javax.xml.datatype.DatatypeFactory;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.GregorianCalendar;

public class BankingSoapFaultExceptionResolver extends SoapFaultMappingExceptionResolver {

    @Override
    protected void customizeFault(Object endpoint, Exception ex, SoapFault fault) {
        if (ex instanceof CoreBankingException bankingEx) {
            try {
                BankingServiceFault faultDetail = new BankingServiceFault();
                faultDetail.setErrorCode(bankingEx.getErrorCode());
                faultDetail.setErrorMessage(bankingEx.getMessage());
                faultDetail.setCorrelationId(bankingEx.getCorrelationId());
                faultDetail.setTimestamp(
                        DatatypeFactory.newInstance()
                                .newXMLGregorianCalendar(GregorianCalendar.from(ZonedDateTime.now(ZoneOffset.UTC)))
                );

                SoapFaultDetail detail = fault.addFaultDetail();
                JAXBContext context = JAXBContext.newInstance(BankingServiceFault.class);
                Marshaller marshaller = context.createMarshaller();
                marshaller.setProperty(Marshaller.JAXB_FRAGMENT, Boolean.TRUE);
                marshaller.marshal(faultDetail, detail.getResult());
            } catch (Exception marshalEx) {
                logger.error("Failed to marshal BankingServiceFault detail", marshalEx);
            }
        }
    }
}