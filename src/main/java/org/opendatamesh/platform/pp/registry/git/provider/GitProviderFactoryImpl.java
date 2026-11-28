package org.opendatamesh.platform.pp.registry.git.provider;

import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepoProviderType;
import org.opendatamesh.platform.git.exceptions.GitProviderConfigurationException;
import org.opendatamesh.platform.git.provider.GitProvider;
import org.opendatamesh.platform.git.provider.GitProviderExtension;
import org.opendatamesh.platform.git.provider.GitProviderIdentifier;
import org.opendatamesh.platform.git.provider.GitProviderModelResourceType;
import org.opendatamesh.platform.git.provider.azure.AzureDevOpsProvider;
import org.opendatamesh.platform.git.provider.azure.credentials.AzureCredentialFactory;
import org.opendatamesh.platform.git.provider.bitbucket.BitbucketProvider;
import org.opendatamesh.platform.git.provider.bitbucket.credentials.BitbucketCredentialFactory;
import org.opendatamesh.platform.git.provider.github.GitHubProvider;
import org.opendatamesh.platform.git.provider.github.credentials.GitHubCredentialFactory;
import org.opendatamesh.platform.git.provider.gitlab.GitLabProvider;
import org.opendatamesh.platform.git.provider.gitlab.credentials.GitLabCredentialFactory;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.util.List;

@Component
public class GitProviderFactoryImpl implements GitProviderFactory {

    private final RestTemplate restTemplate;
    private final GitProviderBaseUrlValidator baseUrlValidator;

    public GitProviderFactoryImpl(RestTemplateBuilder restTemplateBuilder,
                                  GitProviderBaseUrlValidator baseUrlValidator) {
        this.restTemplate = restTemplateBuilder.build();
        this.baseUrlValidator = baseUrlValidator;
    }

    @Override
    public GitProvider buildGitProvider(
            GitProviderIdentifier providerIdentifier,
            HttpHeaders headers
    ) {
        DataProductRepoProviderType providerType = getProviderType(providerIdentifier);
        validateBaseUrl(providerIdentifier);
        return switch (providerType) {
            case GITHUB -> new GitHubProvider(
                    providerIdentifier.baseUrl(),
                    restTemplate,
                    GitHubCredentialFactory.createCredentials(headers)
            );
            case GITLAB -> new GitLabProvider(
                    providerIdentifier.baseUrl(),
                    restTemplate,
                    GitLabCredentialFactory.createCredentials(headers)
            );
            case BITBUCKET -> new BitbucketProvider(
                    providerIdentifier.baseUrl(),
                    restTemplate,
                    BitbucketCredentialFactory.createCredentials(headers)
            );
            case AZURE -> new AzureDevOpsProvider(
                    providerIdentifier.baseUrl(),
                    restTemplate,
                    AzureCredentialFactory.createCredentials(headers)
            );
        };
    }

    @Override
    public GitProviderExtension buildGitProviderExtension(GitProviderIdentifier providerIdentifier) {
        DataProductRepoProviderType providerType = getProviderType(providerIdentifier);
        validateBaseUrl(providerIdentifier);
        return switch (providerType) {
            case BITBUCKET -> new BitbucketProvider(
                    providerIdentifier.baseUrl(),
                    restTemplate,
                    null
            );
            // Per the GitProviderExtension contract, providers without custom resource definitions
            // return an empty list instead of failing.
            case GITHUB, GITLAB, AZURE -> (GitProviderModelResourceType modelResourceType) -> List.of();
        };
    }

    private void validateBaseUrl(GitProviderIdentifier providerIdentifier) {
        // A missing base URL is rejected by the provider constructors themselves.
        if (StringUtils.hasText(providerIdentifier.baseUrl())) {
            baseUrlValidator.validate(providerIdentifier.baseUrl());
        }
    }

    private DataProductRepoProviderType getProviderType(GitProviderIdentifier providerIdentifier) {
        if (providerIdentifier == null) {
            throw new GitProviderConfigurationException("GitProviderIdentifier cannot be null");
        }
        if (providerIdentifier.type() == null) {
            throw new GitProviderConfigurationException("Git provider type cannot be null");
        }
        try {
            return DataProductRepoProviderType.fromString(providerIdentifier.type());
        } catch (IllegalArgumentException e) {
            throw new GitProviderConfigurationException("Unsupported Git provider type: " + providerIdentifier.type());
        }
    }
}
