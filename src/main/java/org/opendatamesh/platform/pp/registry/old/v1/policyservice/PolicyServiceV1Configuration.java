package org.opendatamesh.platform.pp.registry.old.v1.policyservice;

import org.opendatamesh.dpds.parser.IdentifierStrategy;
import org.opendatamesh.platform.pp.registry.client.notification.NotificationClient;
import org.opendatamesh.platform.pp.registry.old.v1.registryservice.RegistryV1PolicyValidationOutboundPort;
import org.opendatamesh.platform.pp.registry.utils.usecases.NotificationEventHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "odm.product-plane.policy-service.active", havingValue = "true")
@ConditionalOnProperty(name = "odm.product-plane.policy-service.version", havingValue = "1")
public class PolicyServiceV1Configuration {
    private static final Logger logger = LoggerFactory.getLogger(PolicyServiceV1Configuration.class);

    @Value("${odm.product-plane.notification-service.active}")
    private boolean notificationServiceActive;
    // Parser used for every descriptor sent to Policy Service V1 (publication and /validate/report).
    // Falls back to the legacy single key odm.descriptor.parser.version, used by earlier releases.
    @Value("${odm.product-plane.policy-service.descriptor.parser.version:${odm.descriptor.parser.version:2}}")
    private String descriptorParserVersion;

    @Bean
    public NotificationEventHandler notificationEventHandlerDpInitializationRequested(
            NotificationClient notificationClient,
            PolicyClientV1 policyClient,
            IdentifierStrategy identifierStrategy) {
        logger.info("Registering NotificationEventHandlerDpInitializationRequested");
        return new NotificationEventHandlerDpInitializationRequested(notificationClient, policyClient, identifierStrategy);
    }

    @Bean
    public NotificationEventHandler notificationEventHandlerDpvPublicationRequested(
            NotificationClient notificationClient,
            PolicyClientV1 policyClient,
            IdentifierStrategy identifierStrategy) {
        logger.info("Registering NotificationEventHandlerDpvPublicationRequested (odm.product-plane.policy-service.descriptor.parser.version={})", descriptorParserVersion);
        return new NotificationEventHandlerDpvPublicationRequested(notificationClient, policyClient, descriptorParserVersion, identifierStrategy);
    }

    @Bean
    public RegistryV1PolicyValidationOutboundPort registryV1PolicyValidationOutboundPort(
            PolicyClientV1 policyClient,
            IdentifierStrategy identifierStrategy) {
        logger.info("Registering Registry V1 policy validation through Policy Service V1 (odm.product-plane.policy-service.descriptor.parser.version={})", descriptorParserVersion);
        return new PolicyServiceV1ValidationOutboundPortImpl(policyClient, identifierStrategy, descriptorParserVersion);
    }
}
