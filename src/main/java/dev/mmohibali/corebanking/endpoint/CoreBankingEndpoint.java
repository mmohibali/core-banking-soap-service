package dev.mmohibali.corebanking.endpoint;

import dev.mmohibali.corebanking.config.WebServiceConfig;
import dev.mmohibali.corebanking.service.CoreBankingLedgerService;
import dev.mmohibali.corebanking.wsdl.*;
import org.springframework.ws.context.MessageContext;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;
import org.springframework.ws.soap.SoapHeader;
import org.springframework.ws.soap.SoapHeaderElement;
import org.springframework.ws.soap.SoapMessage;

import javax.xml.namespace.QName;
import javax.xml.transform.dom.DOMSource;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import java.util.Iterator;
import java.util.UUID;

@Endpoint
public class CoreBankingEndpoint {

    private final CoreBankingLedgerService ledgerService;

    public CoreBankingEndpoint(CoreBankingLedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @PayloadRoot(namespace = WebServiceConfig.NAMESPACE_URI, localPart = "ExecuteTransferRequest")
    @ResponsePayload
    public ExecuteTransferResponse executeTransfer(@RequestPayload ExecuteTransferRequest request,
                                                   MessageContext messageContext) {
        String correlationId = extractCorrelationId(messageContext);
        return ledgerService.executeTransfer(request, correlationId);
    }

    @PayloadRoot(namespace = WebServiceConfig.NAMESPACE_URI, localPart = "GetAccountStatementRequest")
    @ResponsePayload
    public GetAccountStatementResponse getAccountStatement(@RequestPayload GetAccountStatementRequest request,
                                                           MessageContext messageContext) {
        String correlationId = extractCorrelationId(messageContext);
        return ledgerService.getAccountStatement(request, correlationId);
    }

    private String extractCorrelationId(MessageContext messageContext) {
        try {
            if (messageContext != null && messageContext.getRequest() instanceof SoapMessage soapMessage) {
                SoapHeader soapHeader = soapMessage.getSoapHeader();
                if (soapHeader != null) {
                    QName headerName = new QName(WebServiceConfig.NAMESPACE_URI, "RequestMetadataHeader");
                    Iterator<SoapHeaderElement> it = soapHeader.examineHeaderElements(headerName);
                    if (it.hasNext()) {
                        DOMSource source = (DOMSource) it.next().getSource();
                        NodeList children = source.getNode().getChildNodes();
                        for (int i = 0; i < children.getLength(); i++) {
                            Node node = children.item(i);
                            if ("correlationId".equals(node.getLocalName()) && node.getTextContent() != null) {
                                return node.getTextContent().trim();
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // Fall back to generated correlation ID
        }
        return UUID.randomUUID().toString();
    }
}