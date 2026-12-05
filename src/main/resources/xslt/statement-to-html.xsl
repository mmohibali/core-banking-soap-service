<?xml version="1.0" encoding="UTF-8"?>
<xsl:stylesheet version="1.0"
                xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                xmlns:cb="http://mmohibali.dev/soa/corebanking/v1"
                exclude-result-prefixes="cb">

    <xsl:output method="html" encoding="UTF-8" indent="yes" doctype-system="about:legacy-compat"/>

    <xsl:template match="/">
        <xsl:apply-templates select="//cb:GetAccountStatementResponse"/>
    </xsl:template>

    <xsl:template match="cb:GetAccountStatementResponse">
        <html lang="en">
            <head>
                <meta charset="UTF-8"/>
                <title>Account Statement - <xsl:value-of select="cb:iban"/></title>
                <style>
                    body { font-family: 'Segoe UI', Arial, sans-serif; background: #f4f6f9; color: #1f2937; margin: 0; padding: 32px; }
                    .card { max-width: 900px; margin: 0 auto; background: #ffffff; border-radius: 10px; box-shadow: 0 4px 16px rgba(0,0,0,0.08); overflow: hidden; }
                    .header { background: #0f172a; color: #ffffff; padding: 24px 32px; display: flex; justify-content: space-between; align-items: center; }
                    .header h1 { margin: 0; font-size: 20px; letter-spacing: 0.5px; }
                    .badge { padding: 5px 12px; border-radius: 999px; font-size: 12px; font-weight: 700; }
                    .badge-active { background: #10b981; color: #ffffff; }
                    .badge-frozen { background: #ef4444; color: #ffffff; }
                    .summary { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; padding: 24px 32px; background: #f8fafc; border-bottom: 1px solid #e2e8f0; }
                    .metric-label { font-size: 12px; color: #64748b; text-transform: uppercase; letter-spacing: 0.4px; }
                    .metric-value { font-size: 18px; font-weight: 700; margin-top: 4px; }
                    .content { padding: 24px 32px; }
                    table { width: 100%; border-collapse: collapse; margin-top: 12px; font-size: 14px; }
                    th { text-align: left; padding: 12px; background: #f1f5f9; color: #475569; border-bottom: 2px solid #cbd5e1; }
                    td { padding: 12px; border-bottom: 1px solid #e2e8f0; }
                    .debit { color: #dc2626; font-weight: 600; }
                    .credit { color: #059669; font-weight: 600; }
                    .footer { padding: 16px 32px; background: #f8fafc; font-size: 12px; color: #64748b; display: flex; justify-content: space-between; }
                </style>
            </head>
            <body>
                <div class="card">
                    <div class="header">
                        <div>
                            <h1>Core Banking Account Statement</h1>
                            <div style="font-size: 13px; color: #94a3b8; margin-top: 4px;">
                                <xsl:value-of select="cb:accountHolderName"/> • <xsl:value-of select="cb:iban"/>
                            </div>
                        </div>
                        <span>
                            <xsl:attribute name="class">
                                <xsl:text>badge </xsl:text>
                                <xsl:choose>
                                    <xsl:when test="cb:accountStatus = 'ACTIVE'">badge-active</xsl:when>
                                    <xsl:otherwise>badge-frozen</xsl:otherwise>
                                </xsl:choose>
                            </xsl:attribute>
                            <xsl:value-of select="cb:accountStatus"/>
                        </span>
                    </div>

                    <div class="summary">
                        <div>
                            <div class="metric-label">Current Balance</div>
                            <div class="metric-value">
                                <xsl:value-of select="cb:currency"/>
                                <xsl:text> </xsl:text>
                                <xsl:value-of select="format-number(cb:currentBalance, '#,##0.00')"/>
                            </div>
                        </div>
                        <div>
                            <div class="metric-label">Total Debits</div>
                            <div class="metric-value debit">
                                <xsl:value-of select="cb:currency"/>
                                <xsl:text> </xsl:text>
                                <xsl:value-of select="format-number(sum(cb:transactions[cb:direction='DEBIT']/cb:amount), '#,##0.00')"/>
                            </div>
                        </div>
                        <div>
                            <div class="metric-label">Total Credits</div>
                            <div class="metric-value credit">
                                <xsl:value-of select="cb:currency"/>
                                <xsl:text> </xsl:text>
                                <xsl:value-of select="format-number(sum(cb:transactions[cb:direction='CREDIT']/cb:amount), '#,##0.00')"/>
                            </div>
                        </div>
                    </div>

                    <div class="content">
                        <h2 style="margin: 0; font-size: 16px;">
                            Transaction History (<xsl:value-of select="count(cb:transactions)"/>)
                        </h2>

                        <xsl:choose>
                            <xsl:when test="count(cb:transactions) = 0">
                                <p style="color: #64748b; margin-top: 12px;">No transactions recorded for this period.</p>
                            </xsl:when>
                            <xsl:otherwise>
                                <table>
                                    <thead>
                                        <tr>
                                            <th>Transaction ID</th>
                                            <th>Timestamp (UTC)</th>
                                            <th>Type</th>
                                            <th>Counterparty IBAN</th>
                                            <th>Reference</th>
                                            <th style="text-align: right;">Amount</th>
                                        </tr>
                                    </thead>
                                    <tbody>
                                        <xsl:for-each select="cb:transactions">
                                            <tr>
                                                <td><code><xsl:value-of select="cb:transactionId"/></code></td>
                                                <td><xsl:value-of select="substring(cb:timestamp, 1, 19)"/></td>
                                                <td>
                                                    <span>
                                                        <xsl:attribute name="class">
                                                            <xsl:choose>
                                                                <xsl:when test="cb:direction = 'DEBIT'">debit</xsl:when>
                                                                <xsl:otherwise>credit</xsl:otherwise>
                                                            </xsl:choose>
                                                        </xsl:attribute>
                                                        <xsl:value-of select="cb:direction"/>
                                                    </span>
                                                </td>
                                                <td><code><xsl:value-of select="cb:counterpartyIban"/></code></td>
                                                <td><xsl:value-of select="cb:referenceNote"/></td>
                                                <td style="text-align: right;">
                                                    <xsl:attribute name="class">
                                                        <xsl:choose>
                                                            <xsl:when test="cb:direction = 'DEBIT'">debit</xsl:when>
                                                            <xsl:otherwise>credit</xsl:otherwise>
                                                        </xsl:choose>
                                                    </xsl:attribute>
                                                    <xsl:choose>
                                                        <xsl:when test="cb:direction = 'DEBIT'">-</xsl:when>
                                                        <xsl:otherwise>+</xsl:otherwise>
                                                    </xsl:choose>
                                                    <xsl:value-of select="format-number(cb:amount, '#,##0.00')"/>
                                                </td>
                                            </tr>
                                        </xsl:for-each>
                                    </tbody>
                                </table>
                            </xsl:otherwise>
                        </xsl:choose>
                    </div>

                    <div class="footer">
                        <span>Generated via XSLT 1.0 Transformation Engine</span>
                        <span>Namespace: http://mmohibali.dev/soa/corebanking/v1</span>
                    </div>
                </div>
            </body>
        </html>
    </xsl:template>

</xsl:stylesheet>