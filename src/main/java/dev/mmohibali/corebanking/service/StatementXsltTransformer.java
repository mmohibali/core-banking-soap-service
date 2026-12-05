package dev.mmohibali.corebanking.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import javax.xml.XMLConstants;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;

@Service
public class StatementXsltTransformer {

    private static final String XSLT_PATH = "xslt/statement-to-html.xsl";

    public String transformToHtml(String statementSoapOrPayloadXml) {
        try (InputStream xsltStream = new ClassPathResource(XSLT_PATH).getInputStream()) {
            TransformerFactory factory = TransformerFactory.newInstance();
            // Enterprise security hardening: prevent XXE / SSRF attacks during XML processing
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");

            Transformer transformer = factory.newTransformer(new StreamSource(xsltStream));
            StringWriter htmlOutput = new StringWriter();
            transformer.transform(
                    new StreamSource(new StringReader(statementSoapOrPayloadXml)),
                    new StreamResult(htmlOutput)
            );
            return htmlOutput.toString();
        } catch (Exception e) {
            throw new IllegalStateException("XSLT transformation failed", e);
        }
    }
}