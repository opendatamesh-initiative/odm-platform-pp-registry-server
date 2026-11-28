# Backward Compatibility Package (v1.x.x)

## Overview

This package contains features and implementations to ensure backward compatibility with the API and functionalities
exposed by the Registry v1.x.x. It serves as a bridge between legacy clients and the current version of the Registry
service.

## Purpose

As the Registry evolves, breaking changes may be introduced in newer versions. This package provides compatibility
layers, adapters, and migration utilities to support clients that still rely on v1.x.x API contracts and behaviors.

## Package Structure

The `oldv1` package is organized to maintain clear separation between legacy compatibility code and the current
implementation:

- **Controllers**: REST endpoints that mirror v1.x.x API contracts
- **Mappers**: Conversion utilities between v1.x.x and current data models
- **Services**: Compatibility service implementations for v1.x.x workflows
- **Resources**: DTOs and response models matching v1.x.x specifications

## Dependency Rules

### ✅ Allowed Dependencies

**This package CAN depend on code outside this package.**

The backward compatibility layer may import and use:

- Core services and repositories
- Current data models and entities
- Utility classes and shared components
- Infrastructure components

### ❌ Restricted Dependencies

**Code outside this package CAN NOT depend on code inside this package.**

To maintain clean architecture and prevent coupling:

- Core packages must not import from `oldv1`
- New features should not depend on legacy compatibility code
- The main codebase should remain independent of v1.x.x implementations

## Development Guidelines

When adding backward compatibility features:

1. **Isolation**: Keep all v1.x.x compatibility code within this package
2. **Delegation**: Use existing core services rather than duplicating logic
3. **Mapping**: Create clear mapping layers between v1.x.x and current models
4. **Documentation**: Document any differences or limitations in compatibility
5. **Testing**: Include tests that verify v1.x.x API contract compliance

## Migration Path

This package is intended to be temporary. Over time:

- Clients should migrate to the current API version
- Deprecated endpoints should be clearly marked
- Removal timelines should be communicated to stakeholders

## Related Documentation

- [Main README](../../../../../../README.md) - Overall project documentation
- API Documentation - Current API specifications
- Migration Guide - Steps for migrating from v1.x.x to current version

## Registry Service Package (registryservice)

The `org.opendatamesh.platform.pp.registry.old.v1.registryservice` package implements REST endpoints that provide
backward compatibility with the **Registry V1 API**. These endpoints allow legacy clients to interact with the Registry
using the v1.x.x API contracts.

### Endpoints

The `RegistryV1Controller` exposes the following endpoints under the base path `/api/v1/pp/registry`:

| Method | Endpoint                                                                 | Description                                                                                          | Parameters                                                                                                                                                                                                                                               | Response                                                                                                                                                                     | Use Cases                                                                                                                                                                                                                                                                      |
|--------|--------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `GET`  | `/api/v1/pp/registry/products`                                           | Returns a list of Data Products matching the given FQN (v1.x.x format)                               | **Query:**<br/>- `fqn`: Fully qualified name filter (exact match, case-insensitive). If omitted, returns an empty list.                                                                   | List of `RegistryV1DataProductResource` with: `id`, `fullyQualifiedName`, `description`, `domain`                                                                            | • **Legacy Client Integration**: List/find products by FQN without migrating to newer API<br/>• **Search by FQN**: Uses the same search pattern as core (DataProductSearchOptions by FQN)                        |
| `GET`  | `/api/v1/pp/registry/products/{uuid}`                                    | Retrieves a Data Product by identifier in the v1.x.x format                                           | **Path:**<br/>- `uuid`: Data Product identifier (supports both FQN-derived ID from `IdentifierStrategy.getId(fqn)` and real V2 data product UUID)                                                                                                        | `RegistryV1DataProductResource` with: `id`, `fullyQualifiedName`, `description`, `domain`                                                                                    | • **Legacy Client Integration**: Get product metadata without migrating to newer API<br/>• **Dual ID Support**: Use either FQN-derived ID (legacy) or database UUID (V2)                                        |
| `GET`  | `/api/v1/pp/registry/products/{id}/versions/{version}`                   | Retrieves a Data Product Version descriptor in the v1.x.x format with variable placeholders resolved | **Path:**<br/>- `id`: Data Product identifier (supports both old parser ID generated from FQN and database UUID)<br/>- `version`: Version number<br/><br/>**Query (optional):**<br/>- `format`: Serialization format (`canonical` default, `normalized`) | JSON string containing the Data Product Version descriptor with all `${variableName}` placeholders replaced by their actual values                                           | • **Legacy Client Integration**: Retrieve descriptors without migrating to newer API versions<br/>• **Variable Resolution**: Get fully resolved descriptors with variables substituted<br/>• **Format Compatibility**: Support canonical/normalized formats for legacy clients |
| `GET`  | `/api/v1/pp/registry/products/{id}/versions/{version}/variables`         | Retrieves all descriptor variables for a specific Data Product Version                               | **Path:**<br/>- `id`: Data Product identifier (supports both old parser ID generated from FQN and database UUID)<br/>- `version`: Version number                                                                                                         | List of `RegistryV1VariableResource` objects (V1 contract) with:<br/>- `id`: Variable sequence identifier<br/>- `name`: Variable key<br/>- `value`: Current variable value | • **Variable Discovery**: Discover all variables referenced in a descriptor<br/>• **Variable Management**: View all customizable variables<br/>• **Auto-Initialization**: Automatically creates missing variables from descriptor placeholders with default values             |
| `PUT`  | `/api/v1/pp/registry/products/{id}/versions/{version}/variables/{varId}` | Updates the value of a specific descriptor variable                                                  | **Path:**<br/>- `id`: Data Product identifier (supports both old parser ID generated from FQN and database UUID)<br/>- `version`: Version number<br/>- `varId`: Variable sequence identifier<br/><br/>**Query:**<br/>- `value`: New value to assign      | Updated `RegistryV1VariableResource` object (`id`, `name`, `value`)                                                                                                                                  | • **Variable Configuration**: Set custom values (environment URLs, credentials, config params)<br/>• **Dynamic Descriptor Resolution**: Customize descriptors at runtime<br/>• **Environment-Specific Values**: Different values per environment (dev/staging/prod)            |
| `POST` | `/api/v1/pp/registry/validate/report`                                    | Returns a V1 validation report for a Data Product Version descriptor (syntax and/or policy validation) | **Body:** `RegistryV1DataProductValidationRequestResource`<br/>- `validateSyntax`: run structural validation (default `true`)<br/>- `validatePolicies`: run policy validation via Policy Service V1 (default `true`)<br/>- `dataProductVersion`: DPDS descriptor (JSON) | `RegistryV1DataProductValidationResponseResource`: `syntaxValidationResult` (when syntax requested), `policiesValidationResults` (map of policy name → result). Always 200 OK; validity is in the body. On policy client exception returns 500 with `ServerError`. | • **Syntax-Only**: Request `validateSyntax=true`, `validatePolicies=false` — get descriptor structure outcome; `policiesValidationResults` empty<br/>• **Policy-Only**: Request `validatePolicies=true`, `validateSyntax=false` — get policy results per evaluated policy<br/>• **Both**: Request both flags — syntax + policy results; policy client invoked for data product and data product version policies<br/>• **Syntax Failures**: Invalid descriptor (e.g. missing `info`) → `syntaxValidationResult.validated=false`, `validationOutput` with error details<br/>• **Policy Failures**: Policy service returns violation → corresponding entry in `policiesValidationResults` with `validated=false`<br/>• **Policy Disabled**: If Policy Service is not active and `validatePolicies=true`, response includes `PolicyServiceNotActive` in `policiesValidationResults` with explanatory message<br/>• **Policy State**: When validating policies, currentState = most recent existing APPROVED DPV for same FQN; afterState = passed descriptor; both sent in event format to Policy Service V1 (parsed with the old parser when `odm.product-plane.policy-service.descriptor.parser.version` is 1) |

**Technical Details**:

- All endpoints use the **old DPDSParser** (v1.x.x) to ensure exact compatibility with v1.x.x output format
- **Product ID Lookup**: The `id` path parameter supports dual lookup:
    - **Old Parser ID**: ID generated from the Data Product's FQN (Fully Qualified Name) using the old parser's
      `IdentifierStrategy`. This allows legacy clients using v1.x.x IDs to continue working without migration.
    - **Database UUID**: The actual UUID stored in the database for the Data Product. This enables newer clients to use
      the standard UUID format.
    - The lookup performs a case-insensitive comparison against both formats, ensuring compatibility with both legacy
      and current systems.
    - The legacy id is a hash of the FQN, so it cannot be queried directly: when the id is not a database UUID, all the
      Data Products are scanned page by page (sorted by UUID), so the lookup works with any number of Data Products.
- **Published versions only**: the descriptor and variables endpoints only serve `APPROVED` Data Product Versions, as
  Registry V1 only exposed published versions. `PENDING` and `REJECTED` versions return `404 Not Found`.
- Variable placeholders (`${variableName}`) are extracted from descriptors and can be managed via the variables
  endpoints
- Variable values are properly escaped when used in descriptor serialization to ensure valid JSON output
- Variables are serialized as `{"id", "name", "value"}`, the Registry V1 contract expected by V1 clients (e.g. DevOps
  V1). The names `variableName`/`variableValue` used by earlier releases of this layer are still accepted on input
- The Get Variables endpoint automatically creates missing variables referenced in descriptors but not yet stored in the
  database
- **Validate Report**: The POST validate/report endpoint returns HTTP 200 for all validation outcomes; validity is
  expressed in the response body (`syntaxValidationResult.validated`, per-policy `validated` in `policiesValidationResults`).
  When policy validation is requested, the most recent existing `APPROVED` Data Product Version for the same FQN is used as
  `currentState` (beforeState) and the request descriptor as `afterState`; both are sent to the Policy Service V1 in
  event format, in the same shape used during publication: they are parsed with the old parser when
  `odm.product-plane.policy-service.descriptor.parser.version` selects it (see the Policy Service configuration below). If the policy client throws an unexpected exception, the endpoint returns
  500 with error type `ServerError`.

> [!NOTE]
> This layer maintains strict backward compatibility by using the **old Data Product Descriptor parser** (from
`org.opendatamesh.dpds.parser` v1.x.x dependencies). This ensures that the JSON structure and serialization format
> exactly match what the Registry V1 produced, preserving compatibility with legacy clients and tools.
> The old parser is used for transformation only: schema validation is disabled, so parsing never downloads the DPDS
> JSON schema. If the old parser cannot transform a descriptor, the stored descriptor is returned unchanged (a warning is
> logged).

### Configuration

The Registry V1 endpoints use an `IdentifierStrategy` to generate IDs from Data Product FQNs (Fully Qualified Names) for
backward compatibility. This strategy is configured via the `odm.organization.name` property.

To configure the IdentifierStrategy, add the following property to your `application.yml` (or
`application-{profile}.yml`):

```yaml
odm:
  organization:
    name: org.opendatamesh  # Default value if not specified
```

#### Properties Description

| Property                | Description                                                                                                                                                                        | Required | Default Value      |
|-------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|----------|--------------------|
| `odm.organization.name` | Organization name used by the IdentifierStrategy of the old parser, in the legacy id lookup, in the Policy Service V1 integration (data product id sent to the policies) and when the old parser generates missing FQNs (`urn:<organization>:...`). | No       | `org.opendatamesh` |
| `odm.product-plane.registry-service.v1.descriptor.parser.version` | Descriptor parser for the Registry V1 descriptor endpoint: any `1.x` value (`1`, `1.0`, `1.0.0`) = old 1.x parser (transforms content), any other value (e.g. `2`) = descriptor as stored. Falls back to the legacy key `odm.descriptor.parser.version` when not set. | No | `1` |

**Important Notes**:

- The `IdentifierStrategy` uses this organization name, matching the behavior of Registry V1. The same strategy bean is
  used by every v1 path (descriptor endpoint, legacy id lookup, `/validate/report`, Policy Service V1 event handlers).
- Data Product ids are derived from the FQN only (name-based UUID); the organization name is used when the old parser
  has to generate an FQN that is missing in the descriptor.
- If you're migrating from Registry V1, ensure this value matches the organization name used in your previous
  installation to maintain ID compatibility.
- Changing this value will result in different IDs being generated for the same FQNs, which may break compatibility with
  existing legacy clients.

## Policy Service Package (policyservice)

The `org.opendatamesh.platform.pp.registry.old.v1.policyservice` package implements the integration with the **Policy
Service V1**.

### Responsibility

This package acts as a bridge between the Registry's lifecycle events and the external Policy Service V1. It enforces
governance policies by validating Data Product creation and publication requests before they are finalized.

### Core Workflow

The integration follows an event-driven pattern:

1. **Intercept**: The system listens for specific "Requested" notifications:
    - `NotificationEventHandlerDpInitializationRequested`: Triggered when a new Data Product is created (but not yet
      active).
    - `NotificationEventHandlerDpvPublicationRequested`: Triggered when a new Data Product Version is published.
2. **Evaluate**: It constructs a validation request containing Data Product metadata and sends it to the configured
   Policy Service V1 via `PolicyClientV1`.
3. **React**: Based on the Policy Service response (`VALID` or `INVALID`):
    - **Approved**: Emits an approval event (e.g., `EventEmittedDataProductInitializationApproved`), allowing the
      process to complete.
    - **Rejected**: Emits a rejection event (e.g., `EventEmittedDataProductInitializationRejected`), halting the
      process.
    - **Evaluation failure**: If the evaluation cannot be performed (policy client error, empty response, request
      mapping error), the failure is logged with its cause and a rejection event is emitted, so the resource does not
      stay pending. A failure while emitting the approval or rejection outcome is not turned into a rejection: it
      propagates, so the notification is marked as failed.
4. **Policy input**: the states sent to the Policy Service omit null fields, in both the publication handlers and
   `/validate/report` (e.g. a missing data product description is omitted, not sent as `""`).

### Components

- **Event Handlers**: Classes prefixed with `NotificationEventHandler` that contain the logic to process specific
  registry events.
- **DTOs**: Classes like `PolicyResPolicyEvaluationRequest` and `PolicyResValidationResponse` that map the
  request/response structure of the Policy Service V1 API.
- **Client**: `PolicyClientV1Impl` encapsulates the REST calls to the Policy Service.

> [!NOTE]
> This layer maintains strict backward compatibility with existing policies by using the **old Data Product Descriptor
parser** (from `org.opendatamesh.dpds.parser` v1.x.x dependencies). This ensures that the JSON structure sent to the
> Policy Service (specifically the `dataProductVersion` field) mimics exactly what the Registry V1 produced, preserving
> side effects and field mappings relied upon by legacy OPA policies.

### Configuration

To enable the retro-compatibility mode with Policy Service V1, you need to configure the following properties in your
`application.yml` (or `application-{profile}.yml`):

```yaml
odm:
  product-plane:
    policy-service:
      active: true
      version: 1 # This explicitly enables the V1 compatibility layer (PolicyServiceV1Configuration)
      address: http://my-policy-service:8001
```

### Properties Description

| Property                                                     | Description                                                                                                              | Required | Value                        |
|--------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------|----------|------------------------------|
| `odm.product-plane.policy-service.active`                    | Enables the Policy Service integration                                                                                   | Yes      | `true`                       |
| `odm.product-plane.policy-service.version`                   | Specifies the Policy Service version. Set to `1` to activate the retro-compatibility package.                            | Yes      | `1`                          |
| `odm.product-plane.policy-service.address`                   | The base URL of the Policy Service V1 instance.                                                                          | Yes      | e.g. `http://localhost:8001` |
| `odm.product-plane.policy-service.descriptor.parser.version` | Descriptor parser for every descriptor sent to Policy Service V1, both on publication and in `/api/v1/pp/registry/validate/report`: any `1.x` value (`1`, `1.0`, `1.0.0`) = old 1.x parser, any other value (e.g. `2`) = descriptor as stored. Falls back to the legacy key `odm.descriptor.parser.version` when not set. | No       | `2` (default)                |
| `odm.descriptor.parser.version` | Legacy single key of earlier releases, still honoured as fallback for both parser version keys above. | No | not set |

> [!IMPORTANT]
> `/api/v1/pp/registry/validate/report` follows `odm.product-plane.policy-service.descriptor.parser.version` (default `2`),
> so it sends the same shape as publication. Earlier releases used the registry key (default `1`) for this endpoint:
> set the policy-service key to `1` to keep the old parser output in validation reports.

When these properties are set, the application will load the `OldV1` configuration classes (
`PolicyServiceV1Configuration`, `PolicyClientV1Config`) and disable the V2/current implementation if it's conditional on
version not being 1 (or default).