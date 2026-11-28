-- Database-level guarantees for the natural keys checked by the CRUD services
-- (validateNaturalKeyConstraints): the service checks alone are subject to races between concurrent requests.
-- All the checks are case-insensitive, hence the lower() expressions.
-- NOTE: this migration fails if the tables already contain duplicates for these keys; they must be cleaned up first.

-- DataProductsServiceImpl: FQN is unique
create unique index if not exists ux_data_products_fqn
    on data_products (lower(fqn));

-- DataProductsServiceImpl: name + domain is unique
create unique index if not exists ux_data_products_name_domain
    on data_products (lower(name), lower(domain));

-- DataProductVersionCrudServiceImpl: version number is unique within a data product
create unique index if not exists ux_data_products_versions_version_number
    on data_products_versions (data_product_uuid, lower(descriptor_version_number));

-- DataProductVersionCrudServiceImpl: tag (when set, i.e. not blank) is unique within a data product
create unique index if not exists ux_data_products_versions_tag
    on data_products_versions (data_product_uuid, lower(tag))
    where tag is not null and trim(tag) <> '';

-- DescriptorVariableCrudServiceImpl: variable key is unique within a data product version
create unique index if not exists ux_data_products_descriptor_variables_key
    on data_products_descriptor_variables (data_product_version_uuid, lower(variable_key));
