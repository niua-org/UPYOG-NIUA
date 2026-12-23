package org.egov.pg;

import org.springframework.mock.env.MockEnvironment;

public final class AppPropertiesEnvironment {

    private AppPropertiesEnvironment() {
    }

    public static MockEnvironment create() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("pg.earlyReconcileJobRunInterval.mins", "15");
        env.setProperty("pg.earlyReconcileJobRunIntervalRefund.mins", "30");
        env.setProperty("persister.save.pg.txns", "save-pg-txns");
        env.setProperty("persister.update.pg.txns", "update-pg-txns");
        env.setProperty("persister.save.pg.txnsDump", "save-pg-txns-dump");
        env.setProperty("persister.update.pg.txnsDump", "update-pg-txns-dump");
        env.setProperty("egov.idgen.host", "http://localhost:8088/");
        env.setProperty("egov.idgen.path", "egov-idgen/id/_generate");
        env.setProperty("egov.idgen.ack.name", "pg.txnid");
        env.setProperty("egov.idgen.ack.format", "PG_PG_[cy:yyyy_MM_dd]_[SEQ_EG_PG_TXN]_[d{2}]");
        env.setProperty("egov.idgen.ref.name", "pg.refundid");
        env.setProperty("egov.idgen.ref.format", "PG_RF_[cy:yyyy_MM_dd]_[SEQ_EG_PG_REFUND]");
        env.setProperty("persister.save.pg.refund", "save-pg-refund-txns");
        env.setProperty("persister.update.pg.refund", "update-pg-refund-txns");
        env.setProperty("egov.collectionservice.payment.refund", "payment-refund-txn");
        env.setProperty("egov.collectionservice.host", "http://localhost:8095/");
        env.setProperty("egov.collectionservice.create.path", "collection-services/receipts/_create");
        env.setProperty("egov.collectionservice.validate.path", "collection-services/receipts/_validate");
        env.setProperty("egov.bankaccountservice.host", "http://localhost:8090/");
        env.setProperty("egov.bankaccountservice.path", "egf-master/bankaccounts/_search");
        env.setProperty("egov.collectionservice.payment.create.path", "collection-services/payments/_create");
        env.setProperty("egov.collectionservice.payment.validate.path", "collection-services/payments/_validate");
        env.setProperty("egov.userservice.host", "http://localhost:8081/");
        env.setProperty("egov.userservice.create.path", "user/users/_createnovalidate");
        env.setProperty("egov.userservice.search.path", "user/v1/_search");
        env.setProperty("pg.is.user.create.enabled", "true");
        env.setProperty("notification.sms.enabled", "true");
        env.setProperty("egov.localization.statelevel", "true");
        env.setProperty("egov.localization.host", "http://localhost:8082/");
        env.setProperty("egov.localization.context.path", "localization/messages/v1");
        env.setProperty("egov.localization.search.endpoint", "_search");
        env.setProperty("kafka.topics.notification.sms", "egov.core.notification.sms");
        env.setProperty("egov.application.pay.link", "citizen/pay");
        env.setProperty("egov.url.shortner.host", "http://localhost:8083/");
        env.setProperty("egov.url.shortner.endpoint", "egov-url-shortening/shortener");
        env.setProperty("egov.billing.service.host", "http://localhost:8084/");
        env.setProperty("egov.bill.searchendpoint", "billing-service/bill/v2/_search");
        env.setProperty("notification.url", "http://localhost:8085/");
        env.setProperty("state.level.tenant.id", "pg");
        env.setProperty("egov.pg.reconciliation.system.user.uuid", "b405e4d0-99ec-41b1-92e7-2ebda0321e0d");
        env.setProperty("egov.pgdetail.host", "http://localhost:8098/");
        env.setProperty("egov.pgdetail.path", "pg-detail/_get");
        env.setProperty("internal.microservice.role.name", "Internal Microservice Role");
        env.setProperty("internal.microservice.role.code", "INTERNAL_MICROSERVICE_ROLE");
        env.setProperty("internal.microservice.user.name", "Internal Microservice User");
        env.setProperty("internal.microservice.user.username", "INTERNAL_USER");
        env.setProperty("internal.microservice.user.mobilenumber", "9999999999");
        env.setProperty("internal.microservice.user.type", "SYSTEM");
        return env;
    }
}