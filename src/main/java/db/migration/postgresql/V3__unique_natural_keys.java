package db.migration.postgresql;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.Statement;
import java.util.List;

/**
 * Database-level guarantees for the natural keys checked by the CRUD services
 * (validateNaturalKeyConstraints): the service checks alone are subject to races between concurrent requests.
 * All the checks are case-insensitive, hence the lower() expression indexes.
 * <p>
 * Written as a Java migration because expression and partial indexes are PostgreSQL-only: the H2 database used by
 * the "dev" profile runs the same postgresql migrations but cannot parse them, so on H2 this migration is a no-op.
 * <p>
 * NOTE: this migration fails if the tables already contain duplicates for these keys; they must be cleaned up first.
 */
public class V3__unique_natural_keys extends BaseJavaMigration {

    private static final List<String> STATEMENTS = List.of(
            // DataProductsServiceImpl: FQN is unique
            "create unique index if not exists ux_data_products_fqn on data_products (lower(fqn))",
            // DataProductsServiceImpl: name + domain is unique
            "create unique index if not exists ux_data_products_name_domain on data_products (lower(name), lower(domain))",
            // DataProductVersionCrudServiceImpl: version number is unique within a data product
            "create unique index if not exists ux_data_products_versions_version_number"
                    + " on data_products_versions (data_product_uuid, lower(descriptor_version_number))",
            // DataProductVersionCrudServiceImpl: tag (when set, i.e. not blank) is unique within a data product
            "create unique index if not exists ux_data_products_versions_tag"
                    + " on data_products_versions (data_product_uuid, lower(tag))"
                    + " where tag is not null and trim(tag) <> ''",
            // DescriptorVariableCrudServiceImpl: variable key is unique within a data product version
            "create unique index if not exists ux_data_products_descriptor_variables_key"
                    + " on data_products_descriptor_variables (data_product_version_uuid, lower(variable_key))"
    );

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        String product = connection.getMetaData().getDatabaseProductName();
        if (product == null || !product.toLowerCase().contains("postgresql")) {
            return;
        }
        try (Statement statement = connection.createStatement()) {
            for (String sql : STATEMENTS) {
                statement.execute(sql);
            }
        }
    }
}
