package com.manpower.common.crypto;

import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.sql.DataSource;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Re-encrypts every encrypted column from an old field-encryption key to a new one --
 * run manually (never scheduled: needs human coordination, backup first, switch keys,
 * confirm every app instance restarted with the new key before the old one is
 * retired). Activate with {@code --spring.profiles.active=rotate-key
 * --old-key=... --new-key=... [--dry-run]}.
 *
 * Operates via raw JDBC, bypassing the entity layer and EncryptedStringConverter
 * entirely (which is wired to a single injected key, not an arbitrary old/new pair at
 * runtime) -- same reasoning as the Django project's rotate_encryption_key command
 * using a raw cursor: this avoids the ORM's own encrypt/decrypt getting confused about
 * which key a given row is currently under mid-rotation.
 *
 * The Django version discovers encrypted fields via runtime reflection over every
 * installed model. There's no equivalent for "every JPA attribute using
 * EncryptedStringConverter" in the standard JPA Metamodel API (converter usage isn't
 * exposed there), so this keeps an explicit list instead -- deliberately, not an
 * oversight: a new encrypted column added later must be added here too.
 */
@Component
@Profile("rotate-key")
public class RotateEncryptionKeyRunner implements ApplicationRunner {

    private record EncryptedColumn(String table, String column, String pkColumn) {
    }

    private static final List<EncryptedColumn> ENCRYPTED_COLUMNS = List.of(
            new EncryptedColumn("accounts_user", "mfa_secret", "id"),
            new EncryptedColumn("employees_employee", "national_id", "id"),
            new EncryptedColumn("leave_leaverequest", "reason", "id"),
            new EncryptedColumn("compliance_datasubjectrequest", "detail", "id"));

    private final DataSource dataSource;

    public RotateEncryptionKeyRunner(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) throws SQLException {
        SecretKey oldKey = AesGcmCodec.keyFromBase64(requireArg(args, "old-key"));
        SecretKey newKey = AesGcmCodec.keyFromBase64(requireArg(args, "new-key"));
        boolean dryRun = args.containsOption("dry-run");

        long totalChanged = 0;
        try (Connection connection = dataSource.getConnection()) {
            for (EncryptedColumn column : ENCRYPTED_COLUMNS) {
                long changed = rotateColumn(connection, column, oldKey, newKey, dryRun);
                totalChanged += changed;
                System.out.printf(
                        "%s.%s：%d 筆%s%n", column.table(), column.column(), changed, dryRun ? "（模擬，未寫入）" : "已更新");
            }
        }

        System.out.println(dryRun
                ? "dry-run 模式，共 " + totalChanged + " 筆待更新，未寫入任何變更"
                : "金鑰輪替完成，共更新 " + totalChanged + " 筆。"
                        + "請確認所有應用程式實例的 JAVA_FIELD_ENCRYPTION_KEY 環境變數已換成新金鑰並重啟後，"
                        + "再將舊金鑰從金鑰管理系統中移除。");
    }

    private long rotateColumn(Connection connection, EncryptedColumn column, SecretKey oldKey, SecretKey newKey, boolean dryRun)
            throws SQLException {
        String selectSql = "SELECT %s, %s FROM %s WHERE %s IS NOT NULL AND %s <> ''"
                .formatted(column.pkColumn(), column.column(), column.table(), column.column(), column.column());

        List<UUID> pks = new ArrayList<>();
        List<String> reEncrypted = new ArrayList<>();
        try (var statement = connection.createStatement(); var resultSet = statement.executeQuery(selectSql)) {
            while (resultSet.next()) {
                UUID pk = (UUID) resultSet.getObject(1);
                String value = resultSet.getString(2);
                try {
                    String plaintext = AesGcmCodec.decrypt(value, oldKey);
                    reEncrypted.add(AesGcmCodec.encrypt(plaintext, newKey));
                    pks.add(pk);
                } catch (GeneralSecurityException e) {
                    System.err.printf("%s.%s pk=%s 無法用舊金鑰解密，略過%n", column.table(), column.column(), pk);
                }
            }
        }

        if (!dryRun && !pks.isEmpty()) {
            String updateSql = "UPDATE %s SET %s = ? WHERE %s = ?".formatted(column.table(), column.column(), column.pkColumn());
            try (var update = connection.prepareStatement(updateSql)) {
                for (int i = 0; i < pks.size(); i++) {
                    update.setString(1, reEncrypted.get(i));
                    update.setObject(2, pks.get(i));
                    update.addBatch();
                }
                update.executeBatch();
            }
        }

        return pks.size();
    }

    private String requireArg(ApplicationArguments args, String name) {
        List<String> values = args.getOptionValues(name);
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("Missing required argument: --" + name + "=<value>");
        }
        return values.get(0);
    }
}
