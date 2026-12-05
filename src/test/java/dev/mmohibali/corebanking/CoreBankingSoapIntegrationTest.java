package dev.mmohibali.corebanking;

import dev.mmohibali.corebanking.service.StatementXsltTransformer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.ws.test.server.MockWebServiceClient;
import org.springframework.ws.test.server.ResponseActions;
import org.springframework.xml.transform.StringSource;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.ws.test.server.RequestCreators.withSoapEnvelope;
import static org.springframework.ws.test.server.ResponseMatchers.*;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CoreBankingSoapIntegrationTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private StatementXsltTransformer xsltTransformer;

    private MockWebServiceClient mockClient;

    @BeforeEach
    void setUp() {
        mockClient = MockWebServiceClient.createClient(applicationContext);
    }

    @Test
    void executeTransfer_happyPath_updatesLedgerAndReturnsCompleted() throws Exception {
        String idempotencyKey = UUID.randomUUID().toString();
        String corrId = UUID.randomUUID().toString();

        String soapRequest = buildTransferEnvelope(
                corrId, idempotencyKey,
                "PK36SCBL0000001123456702",
                "PK42HABB0000009988776601",
                "15000.00", "PKR", "Invoice #4021 Settlement"
        );

        String responseXml = sendAndCaptureResponse(soapRequest, false);
        assertTrue(responseXml.contains("<ns2:status>COMPLETED</ns2:status>")
                || responseXml.contains(":status>COMPLETED</"));
        assertTrue(responseXml.contains("235000.00"));
    }

    @Test
    void executeTransfer_duplicateIdempotencyKey_preventsDoubleDebit() throws Exception {
        String sameIdempotencyKey = UUID.randomUUID().toString();
        String soapRequest = buildTransferEnvelope(
                UUID.randomUUID().toString(), sameIdempotencyKey,
                "PK36SCBL0000001123456702",
                "PK42HABB0000009988776601",
                "10000.00", "PKR", "Retry-safe payment"
        );

        String firstResponse = sendAndCaptureResponse(soapRequest, false);
        String secondResponse = sendAndCaptureResponse(soapRequest, false);

        assertTrue(firstResponse.contains("240000.00"));
        assertTrue(secondResponse.contains("240000.00"), "Duplicate idempotencyKey must not debit twice");
    }

    @Test
    void executeTransfer_insufficientFunds_returnsStructuredSoapFaultWithCorrelationId() throws Exception {
        String corrId = UUID.randomUUID().toString();
        String soapRequest = buildTransferEnvelope(
                corrId, UUID.randomUUID().toString(),
                "PK36SCBL0000001123456702",
                "PK42HABB0000009988776601",
                "999999.00", "PKR", "Overdraft attempt"
        );

        String faultXml = sendAndCaptureResponse(soapRequest, true);
        assertTrue(faultXml.contains("ERR_INSUFFICIENT_FUNDS"));
        assertTrue(faultXml.contains(corrId), "SOAP Fault detail must echo caller correlationId");
    }

    @Test
    void executeTransfer_frozenAccount_returnsAccountFrozenFault() throws Exception {
        String corrId = UUID.randomUUID().toString();
        String soapRequest = buildTransferEnvelope(
                corrId, UUID.randomUUID().toString(),
                "PK99MEZN0000005555555500",
                "PK42HABB0000009988776601",
                "1000.00", "PKR", "Frozen test"
        );

        String faultXml = sendAndCaptureResponse(soapRequest, true);
        assertTrue(faultXml.contains("ERR_ACCOUNT_FROZEN"));
    }

    @Test
    void executeTransfer_invalidIbanFormat_rejectedByXsdValidation() throws Exception {
        String soapRequest = buildTransferEnvelope(
                UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                "INVALID-IBAN-123",
                "PK42HABB0000009988776601",
                "500.00", "PKR", "Schema validation test"
        );

        String faultXml = sendAndCaptureResponse(soapRequest, true);
        assertTrue(faultXml.contains("Validation error") || faultXml.contains("Fault"));
    }

    @Test
    void getAccountStatement_andXsltTransform_producesStyledHtmlReport() throws Exception {
        // First execute a transfer so the statement has a real transaction row
        sendAndCaptureResponse(buildTransferEnvelope(
                UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                "PK36SCBL0000001123456702",
                "PK42HABB0000009988776601",
                "25000.50", "PKR", "Q4 Supplier Payout"
        ), false);

        String statementRequest = """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                                  xmlns:cb="http://mmohibali.dev/soa/corebanking/v1">
                   <soapenv:Header>
                      <cb:RequestMetadataHeader>
                         <cb:correlationId>%s</cb:correlationId>
                         <cb:channelId>JUNIT-SUITE</cb:channelId>
                      </cb:RequestMetadataHeader>
                   </soapenv:Header>
                   <soapenv:Body>
                      <cb:GetAccountStatementRequest>
                         <cb:iban>PK36SCBL0000001123456702</cb:iban>
                      </cb:GetAccountStatementRequest>
                   </soapenv:Body>
                </soapenv:Envelope>
                """.formatted(UUID.randomUUID());

        String soapResponseXml = sendAndCaptureResponse(statementRequest, false);
        String htmlReport = xsltTransformer.transformToHtml(soapResponseXml);

        assertTrue(htmlReport.contains("Core Banking Account Statement"));
        assertTrue(htmlReport.contains("Ali Enterprises Pvt Ltd"));
        assertTrue(htmlReport.contains("Q4 Supplier Payout"));
        assertTrue(htmlReport.contains("25,000.50"));

        // Save a preview artifact you can open in Chrome/Edge
        Path outputPath = Path.of("target", "sample-statement-report.html");
        Files.writeString(outputPath, htmlReport, StandardCharsets.UTF_8);
        assertTrue(Files.exists(outputPath));
    }

    private String sendAndCaptureResponse(String soapRequestXml, boolean expectClientFault) throws Exception {
        ByteArrayOutputStream responseBuffer = new ByteArrayOutputStream();
        ResponseActions actions = mockClient.sendRequest(withSoapEnvelope(new StringSource(soapRequestXml)));

        if (expectClientFault) {
            actions.andExpect(clientOrSenderFault());
        } else {
            actions.andExpect(noFault());
        }

        actions.andExpect((request, response) -> response.writeTo(responseBuffer));
        return responseBuffer.toString(StandardCharsets.UTF_8);
    }

    private String buildTransferEnvelope(String corrId, String idempotencyKey, String sourceIban,
                                         String destIban, String amount, String currency, String note) {
        return """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                                  xmlns:cb="http://mmohibali.dev/soa/corebanking/v1">
                   <soapenv:Header>
                      <cb:RequestMetadataHeader>
                         <cb:correlationId>%s</cb:correlationId>
                         <cb:channelId>JUNIT-SUITE</cb:channelId>
                      </cb:RequestMetadataHeader>
                   </soapenv:Header>
                   <soapenv:Body>
                      <cb:ExecuteTransferRequest>
                         <cb:idempotencyKey>%s</cb:idempotencyKey>
                         <cb:sourceIban>%s</cb:sourceIban>
                         <cb:destinationIban>%s</cb:destinationIban>
                         <cb:amount>%s</cb:amount>
                         <cb:currency>%s</cb:currency>
                         <cb:referenceNote>%s</cb:referenceNote>
                      </cb:ExecuteTransferRequest>
                   </soapenv:Body>
                </soapenv:Envelope>
                """.formatted(corrId, idempotencyKey, sourceIban, destIban, amount, currency, note);
    }
}