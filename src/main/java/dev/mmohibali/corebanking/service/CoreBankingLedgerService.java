package dev.mmohibali.corebanking.service;

import dev.mmohibali.corebanking.exception.CoreBankingException;
import dev.mmohibali.corebanking.wsdl.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.xml.datatype.DatatypeFactory;
import javax.xml.datatype.XMLGregorianCalendar;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CoreBankingLedgerService {

    private static final Logger log = LoggerFactory.getLogger(CoreBankingLedgerService.class);

    private final Map<String, BankAccount> accounts = new ConcurrentHashMap<>();
    private final Map<String, ExecuteTransferResponse> idempotencyStore = new ConcurrentHashMap<>();

    public CoreBankingLedgerService() {
        seedInitialAccounts();
    }

    private void seedInitialAccounts() {
        accounts.put("PK36SCBL0000001123456702", new BankAccount(
                "PK36SCBL0000001123456702", "Ali Enterprises Pvt Ltd", CurrencyCodeType.PKR,
                new BigDecimal("250000.00"), AccountStatusType.ACTIVE));

        accounts.put("PK42HABB0000009988776601", new BankAccount(
                "PK42HABB0000009988776601", "Karachi Logistics Corp", CurrencyCodeType.PKR,
                new BigDecimal("85000.00"), AccountStatusType.ACTIVE));

        accounts.put("PK99MEZN0000005555555500", new BankAccount(
                "PK99MEZN0000005555555500", "Suspended Escrow Account", CurrencyCodeType.PKR,
                new BigDecimal("50000.00"), AccountStatusType.FROZEN));

        accounts.put("US64SVBKUS6S3300958879", new BankAccount(
                "US64SVBKUS6S3300958879", "Global Treasury USD", CurrencyCodeType.USD,
                new BigDecimal("10000.00"), AccountStatusType.ACTIVE));
    }

    public synchronized ExecuteTransferResponse executeTransfer(ExecuteTransferRequest req, String correlationId) {
        log.info("[corrId={}] Processing transfer idempotencyKey={} from={} to={} amount={} {}",
                correlationId, req.getIdempotencyKey(), req.getSourceIban(),
                req.getDestinationIban(), req.getAmount(), req.getCurrency());

        // Idempotency check: prevent duplicate debits on retries
        if (idempotencyStore.containsKey(req.getIdempotencyKey())) {
            log.info("[corrId={}] Returning cached idempotent response for key={}",
                    correlationId, req.getIdempotencyKey());
            return idempotencyStore.get(req.getIdempotencyKey());
        }

        if (req.getSourceIban().equals(req.getDestinationIban())) {
            throw new CoreBankingException("ERR_SAME_ACCOUNT",
                    "Source and destination IBAN cannot be identical.", correlationId);
        }

        BankAccount source = accounts.get(req.getSourceIban());
        if (source == null) {
            throw new CoreBankingException("ERR_ACCOUNT_NOT_FOUND",
                    "Source account not found: " + req.getSourceIban(), correlationId);
        }

        BankAccount destination = accounts.get(req.getDestinationIban());
        if (destination == null) {
            throw new CoreBankingException("ERR_ACCOUNT_NOT_FOUND",
                    "Destination account not found: " + req.getDestinationIban(), correlationId);
        }

        if (source.status == AccountStatusType.FROZEN || destination.status == AccountStatusType.FROZEN) {
            throw new CoreBankingException("ERR_ACCOUNT_FROZEN",
                    "Transfer blocked: one of the accounts is currently FROZEN.", correlationId);
        }

        if (source.currency != req.getCurrency() || destination.currency != req.getCurrency()) {
            throw new CoreBankingException("ERR_CURRENCY_MISMATCH",
                    "Currency mismatch between transfer request and ledger accounts.", correlationId);
        }

        BigDecimal amount = req.getAmount().setScale(2, RoundingMode.HALF_UP);
        if (source.balance.compareTo(amount) < 0) {
            throw new CoreBankingException("ERR_INSUFFICIENT_FUNDS",
                    "Insufficient balance in source account. Available: " + source.balance, correlationId);
        }

        // Execute atomic debit & credit
        source.balance = source.balance.subtract(amount);
        destination.balance = destination.balance.add(amount);

        String txnId = "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        XMLGregorianCalendar now = utcNow();

        source.transactions.add(buildRecord(txnId, now, TransactionDirectionType.DEBIT,
                destination.iban, amount, req.getReferenceNote()));
        destination.transactions.add(buildRecord(txnId, now, TransactionDirectionType.CREDIT,
                source.iban, amount, req.getReferenceNote()));

        ExecuteTransferResponse response = new ExecuteTransferResponse();
        response.setTransactionId(txnId);
        response.setStatus(TransferStatusType.COMPLETED);
        response.setSourceNewBalance(source.balance);
        response.setCurrency(source.currency);
        response.setProcessedAt(now);

        idempotencyStore.put(req.getIdempotencyKey(), response);
        return response;
    }

    public synchronized GetAccountStatementResponse getAccountStatement(GetAccountStatementRequest req, String correlationId) {
        log.info("[corrId={}] Fetching statement for iban={}", correlationId, req.getIban());

        BankAccount account = accounts.get(req.getIban());
        if (account == null) {
            throw new CoreBankingException("ERR_ACCOUNT_NOT_FOUND",
                    "Account not found: " + req.getIban(), correlationId);
        }

        GetAccountStatementResponse response = new GetAccountStatementResponse();
        response.setIban(account.iban);
        response.setAccountHolderName(account.holderName);
        response.setCurrency(account.currency);
        response.setCurrentBalance(account.balance);
        response.setAccountStatus(account.status);
        response.getTransactions().addAll(account.transactions);
        return response;
    }

    private TransactionRecord buildRecord(String txnId, XMLGregorianCalendar timestamp,
                                          TransactionDirectionType direction, String counterpartyIban,
                                          BigDecimal amount, String note) {
        TransactionRecord record = new TransactionRecord();
        record.setTransactionId(txnId);
        record.setTimestamp(timestamp);
        record.setDirection(direction);
        record.setCounterpartyIban(counterpartyIban);
        record.setAmount(amount);
        record.setReferenceNote(note);
        return record;
    }

    private XMLGregorianCalendar utcNow() {
        try {
            return DatatypeFactory.newInstance()
                    .newXMLGregorianCalendar(GregorianCalendar.from(ZonedDateTime.now(ZoneOffset.UTC)));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to construct XMLGregorianCalendar", e);
        }
    }

    private static class BankAccount {
        final String iban;
        final String holderName;
        final CurrencyCodeType currency;
        BigDecimal balance;
        final AccountStatusType status;
        final List<TransactionRecord> transactions = new ArrayList<>();

        BankAccount(String iban, String holderName, CurrencyCodeType currency,
                    BigDecimal balance, AccountStatusType status) {
            this.iban = iban;
            this.holderName = holderName;
            this.currency = currency;
            this.balance = balance;
            this.status = status;
        }
    }
}