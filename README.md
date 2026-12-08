# Core Banking SOAP Web Service (Contract-First SOA)

A Contract-First Enterprise SOAP 1.1 Web Service built with **Java 17**, **Spring Boot Web Services (Spring-WS)**, **XSD/WSDL**, **XXE-hardened XSLT 1.0**, and a full **SoapUI Test Suite & MockService**.

Designed to mirror legacy core-banking ledger backends in Service-Oriented Architecture (SOA) environments—and built to serve as the downstream SOAP target for an **IBM App Connect Enterprise (ACE) v11** REST-to-SOAP Payment Gateway Mediator.

---

## Architecture

```mermaid
flowchart LR
    Client["SOAP Client / SoapUI / IBM ACE"] -->|"SOAP 1.1 + RequestMetadataHeader"| Validator["PayloadValidatingInterceptor\n(Strict XSD Regex & Enum Check)"]
    Validator -->|"Valid XML"| Endpoint["CoreBankingEndpoint\n(Spring-WS / JAXB)"]
    Validator -->|"Schema Violation"| Fault["SOAP Client Fault"]
    Endpoint --> Ledger["CoreBankingLedgerService\n(Thread-Safe & Idempotent)"]
    Ledger -->|"Business Rule Failure"| CustomFault["BankingServiceFault\n(errorCode + correlationId)"]
    Ledger -->|"GetAccountStatementResponse"| XSLT["StatementXsltTransformer\n(XXE-Hardened XSLT 1.0)"]
    XSLT --> HTML["Styled HTML Bank Statement"]
```

---

## Enterprise SOA Capabilities Demonstrated

* **Contract-First XSD Design (`core-banking.xsd`):** Strict `xs:simpleType` restrictions including IBAN regex patterns (`[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}`), UUID v4 validation, 2-decimal positive monetary types, and ISO-4217 currency enumerations.
* **Runtime Schema Validation:** `PayloadValidatingInterceptor` enforces XSD compliance on both inbound requests and outbound responses before business logic executes.
* **Distributed Tracing via SOAP Headers:** Extracts `correlationId` from `<cb:RequestMetadataHeader>` and propagates it through service logs and structured SOAP Fault details.
* **Idempotent Ledger Execution:** Caches results by `idempotencyKey` to prevent duplicate debits during middleware retries.
* **Structured SOAP Faults:** Custom `BankingSoapFaultExceptionResolver` marshals schema-compliant `<BankingServiceFault>` XML details (`ERR_INSUFFICIENT_FUNDS`, `ERR_ACCOUNT_FROZEN`, `ERR_ACCOUNT_NOT_FOUND`, `ERR_CURRENCY_MISMATCH`).
* **XXE-Hardened XSLT 1.0 Engine:** Transforms raw SOAP XML account statements into formatted HTML reports using XPath aggregations (`sum()`, `count()`, `format-number()`).
* **SoapUI TestSuite & MockService:** Committed SoapUI project (`soapui/core-banking-soapui-project.xml`) with positive tests, negative SOAP Fault tests, Schema Compliance assertions, namespace-aware XPath assertions, and a standalone MockService.

---

## Quick Start

### Option 1: Run Locally with Maven
```bash
mvn clean test
mvn spring-boot:run
```

### Option 2: Run via Docker
```bash
docker build -t core-banking-soap-service:1.0 .
docker run -p 8081:8081 --name core-banking-soap core-banking-soap-service:1.0
```

### Live WSDL Endpoint
Once running, view the live WSDL 1.1 contract at:
```text
http://localhost:8081/ws/core-banking.wsdl
```

---

## Seeded Test Accounts

| IBAN | Account Holder | Currency | Opening Balance | Status |
| :--- | :--- | :--- | ---: | :--- |
| `PK36SCBL0000001123456702` | Ali Enterprises Pvt Ltd | PKR | 250,000.00 | `ACTIVE` |
| `PK42HABB0000009988776601` | Karachi Logistics Corp | PKR | 85,000.00 | `ACTIVE` |
| `PK99MEZN0000005555555500` | Suspended Escrow Account | PKR | 50,000.00 | `FROZEN` |
| `US64SVBKUS6S3300958879` | Global Treasury USD | USD | 10,000.00 | `ACTIVE` |

---

## Verification & Test Artifacts

* **JUnit 5 + Spring-WS Integration Suite (`mvn test`):** 6 automated tests covering happy-path transfers, duplicate-idempotency protection, overdraft faults, frozen account faults, XSD regex rejection, and XSLT HTML generation (`target/sample-statement-report.html`).
* **SoapUI Open Source Suite:** Import `soapui/core-banking-soapui-project.xml` into SoapUI 5.x and execute `CoreBankingPortSoap11 TestSuite`.

### SoapUI TestSuite Verification
![SoapUI TestSuite Passing](docs/soapui-testsuite-pass.png)

### XSLT 1.0 HTML Statement Output
![XSLT Account Statement](docs/xslt-statement-report.png)

---

## End-to-End IBM SOA Portfolio Suite

| Layer | Repository | Role |
| :--- | :--- | :--- |
| **1. Synchronous Mediation** | [`ace-fintech-payment-mediator`](https://github.com/mmohibali/ace-fintech-payment-mediator) | REST-to-SOAP gateway in IBM ACE v11 with IBAN masking, SOAP Fault translation, and async MQ audit logging |
| **2. Event-Driven Backbone** | [`ace-mq-pubsub-router`](https://github.com/mmohibali/ace-mq-pubsub-router) | Content-based ESQL Pub/Sub router consuming `AUDIT.TRANSFERS.Q`, fanning out via MQ wildcards, with `BOTHRESH(3)` DLQ recovery |
| **3. Legacy Core Backend** | [`core-banking-soap-service`](https://github.com/mmohibali/core-banking-soap-service) | Contract-first SOAP 1.1 / XSD / WSDL Core Banking ledger in Java 17 (Spring-WS) with XXE-hardened XSLT & SoapUI suite |
