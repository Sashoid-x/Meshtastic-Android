/*
 * Copyright (c) 2026 Meshtastic LLC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.meshtastic.core.database

import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.DeleteColumn
import androidx.room3.DeleteTable
import androidx.room3.RoomDatabase
import androidx.room3.migration.AutoMigrationSpec
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.async.executeSQL
import org.meshtastic.core.common.util.ioDispatcher
import org.meshtastic.core.database.dao.AutomationDao
import org.meshtastic.core.database.dao.BootloaderOtaQuirksDao
import org.meshtastic.core.database.dao.ChannelSetDao
import org.meshtastic.core.database.dao.DeviceHardwareDao
import org.meshtastic.core.database.dao.DeviceLinkDao
import org.meshtastic.core.database.dao.DiscoveryDao
import org.meshtastic.core.database.dao.EventFirmwareEditionDao
import org.meshtastic.core.database.dao.FirmwareReleaseDao
import org.meshtastic.core.database.dao.MaintenanceUf2Dao
import org.meshtastic.core.database.dao.MergeMarkerDao
import org.meshtastic.core.database.dao.MeshLogDao
import org.meshtastic.core.database.dao.MqttRootsDao
import org.meshtastic.core.database.dao.NodeInfoDao
import org.meshtastic.core.database.dao.PacketDao
import org.meshtastic.core.database.dao.QuickChatActionDao
import org.meshtastic.core.database.dao.SignalSampleDao
import org.meshtastic.core.database.dao.TopologyEdgeDao
import org.meshtastic.core.database.dao.TracerouteNodePositionDao
import org.meshtastic.core.database.entity.AutomationLogEntity
import org.meshtastic.core.database.entity.AutomationRuleEntity
import org.meshtastic.core.database.entity.BootloaderOtaQuirksCacheEntity
import org.meshtastic.core.database.entity.ChannelSetEntity
import org.meshtastic.core.database.entity.ContactSettings
import org.meshtastic.core.database.entity.DeviceHardwareEntity
import org.meshtastic.core.database.entity.DeviceLinkEntity
import org.meshtastic.core.database.entity.DiscoveredNodeEntity
import org.meshtastic.core.database.entity.DiscoveryPresetResultEntity
import org.meshtastic.core.database.entity.DiscoverySessionEntity
import org.meshtastic.core.database.entity.EventFirmwareEditionEntity
import org.meshtastic.core.database.entity.FirmwareReleaseEntity
import org.meshtastic.core.database.entity.MaintenanceUf2CacheEntity
import org.meshtastic.core.database.entity.MergeMarkerEntity
import org.meshtastic.core.database.entity.MeshLog
import org.meshtastic.core.database.entity.MetadataEntity
import org.meshtastic.core.database.entity.MqttRootsCacheEntity
import org.meshtastic.core.database.entity.MyNodeEntity
import org.meshtastic.core.database.entity.NodeEntity
import org.meshtastic.core.database.entity.Packet
import org.meshtastic.core.database.entity.PacketFts
import org.meshtastic.core.database.entity.QuickChatAction
import org.meshtastic.core.database.entity.ReactionEntity
import org.meshtastic.core.database.entity.RxSessionEntity
import org.meshtastic.core.database.entity.SignalSampleEntity
import org.meshtastic.core.database.entity.SignalSurveySessionEntity
import org.meshtastic.core.database.entity.TopologyEdge
import org.meshtastic.core.database.entity.TracerouteNodePositionEntity

@Database(
    entities =
    [
        MyNodeEntity::class,
        NodeEntity::class,
        Packet::class,
        PacketFts::class,
        ContactSettings::class,
        MeshLog::class,
        QuickChatAction::class,
        ReactionEntity::class,
        MetadataEntity::class,
        DeviceHardwareEntity::class,
        DeviceLinkEntity::class,
        FirmwareReleaseEntity::class,
        TracerouteNodePositionEntity::class,
        DiscoverySessionEntity::class,
        DiscoveryPresetResultEntity::class,
        DiscoveredNodeEntity::class,
        EventFirmwareEditionEntity::class,
        MergeMarkerEntity::class,
        ChannelSetEntity::class,
        BootloaderOtaQuirksCacheEntity::class,
        MaintenanceUf2CacheEntity::class,
        MqttRootsCacheEntity::class,
        AutomationRuleEntity::class,
        AutomationLogEntity::class,
        TopologyEdge::class,
        SignalSurveySessionEntity::class,
        SignalSampleEntity::class,
        RxSessionEntity::class,
    ],
    autoMigrations =
    [
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13, spec = AutoMigration12to13::class),
        AutoMigration(from = 13, to = 14),
        AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16),
        AutoMigration(from = 16, to = 17),
        AutoMigration(from = 17, to = 18),
        AutoMigration(from = 18, to = 19),
        AutoMigration(from = 19, to = 20),
        AutoMigration(from = 20, to = 21),
        AutoMigration(from = 21, to = 22),
        AutoMigration(from = 22, to = 23),
        AutoMigration(from = 23, to = 24),
        AutoMigration(from = 24, to = 25),
        AutoMigration(from = 25, to = 26),
        AutoMigration(from = 26, to = 27),
        AutoMigration(from = 27, to = 28),
        AutoMigration(from = 28, to = 29),
        AutoMigration(from = 29, to = 30, spec = AutoMigration29to30::class),
        AutoMigration(from = 30, to = 31),
        AutoMigration(from = 31, to = 32),
        AutoMigration(from = 32, to = 33),
        AutoMigration(from = 33, to = 34, spec = AutoMigration33to34::class),
        AutoMigration(from = 34, to = 35, spec = AutoMigration34to35::class),
        AutoMigration(from = 35, to = 36),
        AutoMigration(from = 36, to = 37),
        AutoMigration(from = 37, to = 38),
        AutoMigration(from = 38, to = 39),
        AutoMigration(from = 39, to = 40),
        AutoMigration(from = 40, to = 41),
        AutoMigration(from = 41, to = 42),
        AutoMigration(from = 42, to = 43, spec = AutoMigration42to43::class),
        AutoMigration(from = 43, to = 44),
        AutoMigration(from = 44, to = 45),
        AutoMigration(from = 45, to = 46),
        AutoMigration(from = 46, to = 47),
        AutoMigration(from = 47, to = 48),
        AutoMigration(from = 48, to = 49),
        AutoMigration(from = 49, to = 50),
        AutoMigration(from = 50, to = 51),
        AutoMigration(from = 51, to = 52),
        // 52 -> 53 is the manual MIGRATION_52_53 (FTS rebuild), applied via configureCommon().
        AutoMigration(from = 53, to = 54),
        AutoMigration(from = 54, to = 55),
        AutoMigration(from = 55, to = 56),
        AutoMigration(from = 56, to = 57),
        AutoMigration(from = 57, to = 58),
        AutoMigration(from = 58, to = 59),
        AutoMigration(from = 59, to = 60),
        AutoMigration(from = 60, to = 61),
        AutoMigration(from = 61, to = 62),
        AutoMigration(from = 62, to = 63),
        // 63 -> 64 is the manual MIGRATION_63_64 (log index added in place), applied via configureCommon().
        AutoMigration(from = 64, to = 65),
        // 65 -> 66 is the manual MIGRATION_65_66 (automation tables created), applied via configureCommon().
        // 66 -> 67 is the manual MIGRATION_66_67 (topology_edge table created), applied via configureCommon().
        // 67 -> 68 is the manual MIGRATION_67_68 (mqtt_roots_cache table created & log indexes), applied via
        // configureCommon().
        // 68 -> 69 is the manual MIGRATION_68_69 (nodes.display_name column added), applied via configureCommon().
        // 69 -> 70 is the manual MIGRATION_69_70 (reactions.via_mqtt & transport_mechanism columns added), applied
        // via configureCommon().
        // 70 -> 71 is the manual MIGRATION_70_71 (signal survey tables and log indexes added), applied via
        // configureCommon().
        AutoMigration(from = 71, to = 72, spec = AutoMigration71to72::class),
        AutoMigration(from = 72, to = 73, spec = AutoMigration72to73::class),
    ],
    version = 74,
    exportSchema = true,
)
@androidx.room3.ConstructedBy(MeshtasticDatabaseConstructor::class)
@ColumnTypeConverters(Converters::class)
@androidx.room3.DaoReturnTypeConverters(androidx.room3.paging.PagingSourceDaoReturnTypeConverter::class)
@Suppress("TooManyFunctions") // One accessor per DAO; the count grows with the schema, not with class complexity.
abstract class MeshtasticDatabase : RoomDatabase() {
    abstract fun nodeInfoDao(): NodeInfoDao

    abstract fun packetDao(): PacketDao

    abstract fun meshLogDao(): MeshLogDao

    abstract fun quickChatActionDao(): QuickChatActionDao

    abstract fun deviceHardwareDao(): DeviceHardwareDao

    abstract fun deviceLinkDao(): DeviceLinkDao

    abstract fun firmwareReleaseDao(): FirmwareReleaseDao

    abstract fun tracerouteNodePositionDao(): TracerouteNodePositionDao

    abstract fun discoveryDao(): DiscoveryDao

    abstract fun eventFirmwareEditionDao(): EventFirmwareEditionDao

    abstract fun mergeMarkerDao(): MergeMarkerDao

    abstract fun channelSetDao(): ChannelSetDao

    abstract fun bootloaderOtaQuirksDao(): BootloaderOtaQuirksDao

    abstract fun maintenanceUf2Dao(): MaintenanceUf2Dao

    abstract fun mqttRootsDao(): MqttRootsDao

    abstract fun automationDao(): AutomationDao

    abstract fun topologyEdgeDao(): TopologyEdgeDao

    abstract fun signalSampleDao(): SignalSampleDao

    companion object {
        /**
         * Rebuilds the `packet_fts` FTS5 index from its external-content table.
         *
         * `packet_fts` is an FTS5 external-content table over `packet`, so its shadow tables only stay valid while they
         * agree with the content table's rowids and text. The 51→52 auto-migration recreates `packet`
         * (copy/DROP/RENAME), and 2.8.1 (29321949) upgraders stormed SQLITE_CORRUPT_VTAB (267, "database disk image is
         * malformed") on every subsequent packet write — `clearUnreadCount`, `markAllAsRead`, delete paths — with no
         * self-heal, because [org.meshtastic.core.database.entity.PacketFts]'s sync triggers surface the desync on each
         * write instead of repairing it. FTS5's `rebuild` command regenerates the index wholesale from the content
         * table, so this migration both repairs databases the earlier chain already desynced and re-asserts the
         * invariant for everyone else. Any future migration that recreates `packet` (Room rebuilds the table for any
         * nullability or constraint change) must be followed by the same rebuild.
         */
        internal val MIGRATION_52_53: Migration =
            object : Migration(52, 53) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    connection.executeSQL("INSERT INTO `packet_fts`(`packet_fts`) VALUES('rebuild')")
                }
            }

        private fun SQLiteConnection.hasColumn(table: String, column: String): Boolean =
            prepare("PRAGMA table_info(`$table`)").use { statement ->
                var found = false
                while (statement.step()) {
                    if (statement.getText(1).equals(column, ignoreCase = true)) {
                        found = true
                        break
                    }
                }
                found
            }

        /**
         * Idempotent migration from schema 59 to 60.
         *
         * Upstream 59 added `nodes.key_match` and `nodes.new_public_key`. Advanced mod adds `packet.pinned_message`.
         * Additionally ensures `nodes.heard_on_current_lora` is present for databases upgrading from early mod builds.
         * When upgrading from either upstream 59 or previous advanced mod (which may already have `pinned_message` or
         * lacks `key_match`/`new_public_key`/`heard_on_current_lora`), this migration safely inspects table info to
         * avoid duplicate column errors and ensure both tables match schema 60.
         */
        internal val MIGRATION_59_60: Migration =
            object : Migration(59, 60) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    if (!connection.hasColumn("packet", "pinned_message")) {
                        connection.executeSQL(
                            "ALTER TABLE `packet` ADD COLUMN `pinned_message` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                    if (!connection.hasColumn("nodes", "heard_on_current_lora")) {
                        connection.executeSQL(
                            "ALTER TABLE `nodes` ADD COLUMN `heard_on_current_lora` INTEGER NOT NULL DEFAULT 1",
                        )
                    }
                    if (!connection.hasColumn("nodes", "key_match")) {
                        connection.executeSQL("ALTER TABLE `nodes` ADD COLUMN `key_match` INTEGER NOT NULL DEFAULT 1")
                    }
                    if (!connection.hasColumn("nodes", "new_public_key")) {
                        connection.executeSQL("ALTER TABLE `nodes` ADD COLUMN `new_public_key` BLOB")
                    }
                }
            }

        /** Idempotent migration from schema 58 to 60. */
        internal val MIGRATION_58_60: Migration =
            object : Migration(58, 60) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    if (!connection.hasColumn("packet", "pinned_message")) {
                        connection.executeSQL(
                            "ALTER TABLE `packet` ADD COLUMN `pinned_message` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                    if (!connection.hasColumn("nodes", "heard_on_current_lora")) {
                        connection.executeSQL(
                            "ALTER TABLE `nodes` ADD COLUMN `heard_on_current_lora` INTEGER NOT NULL DEFAULT 1",
                        )
                    }
                    if (!connection.hasColumn("nodes", "key_match")) {
                        connection.executeSQL("ALTER TABLE `nodes` ADD COLUMN `key_match` INTEGER NOT NULL DEFAULT 1")
                    }
                    if (!connection.hasColumn("nodes", "new_public_key")) {
                        connection.executeSQL("ALTER TABLE `nodes` ADD COLUMN `new_public_key` BLOB")
                    }
                }
            }

        /** Idempotent migration from schema 58 to 59. */
        internal val MIGRATION_58_59: Migration =
            object : Migration(58, 59) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    if (!connection.hasColumn("packet", "pinned_message")) {
                        connection.executeSQL(
                            "ALTER TABLE `packet` ADD COLUMN `pinned_message` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                    if (!connection.hasColumn("nodes", "heard_on_current_lora")) {
                        connection.executeSQL(
                            "ALTER TABLE `nodes` ADD COLUMN `heard_on_current_lora` INTEGER NOT NULL DEFAULT 1",
                        )
                    }
                    if (!connection.hasColumn("nodes", "key_match")) {
                        connection.executeSQL("ALTER TABLE `nodes` ADD COLUMN `key_match` INTEGER NOT NULL DEFAULT 1")
                    }
                    if (!connection.hasColumn("nodes", "new_public_key")) {
                        connection.executeSQL("ALTER TABLE `nodes` ADD COLUMN `new_public_key` BLOB")
                    }
                }
            }

        /**
         * Idempotent migration from schema 61 to 62.
         *
         * Ensures `nodes.soil_water_metrics` and `device_hardware.is_maker` are present.
         */
        internal val MIGRATION_61_62: Migration =
            object : Migration(61, 62) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    if (!connection.hasColumn("nodes", "soil_water_metrics")) {
                        connection.executeSQL(
                            "ALTER TABLE `nodes` ADD COLUMN `soil_water_metrics` BLOB NOT NULL DEFAULT x''",
                        )
                    }
                    if (!connection.hasColumn("device_hardware", "is_maker")) {
                        connection.executeSQL(
                            "ALTER TABLE `device_hardware` ADD COLUMN `is_maker` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                }
            }

        /**
         * Idempotent migration from schema 62 to 63.
         *
         * Ensures `nodes.soil_water_metrics` and `device_hardware.is_maker` are present for databases that upgraded to
         * 62 before soil_water_metrics was merged into the local branch, and adds `reactions.xeddsa_signed` and
         * `reactions.ack_proof_status`.
         */
        internal val MIGRATION_62_63: Migration =
            object : Migration(62, 63) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    if (!connection.hasColumn("nodes", "soil_water_metrics")) {
                        connection.executeSQL(
                            "ALTER TABLE `nodes` ADD COLUMN `soil_water_metrics` BLOB NOT NULL DEFAULT x''",
                        )
                    }
                    if (!connection.hasColumn("device_hardware", "is_maker")) {
                        connection.executeSQL(
                            "ALTER TABLE `device_hardware` ADD COLUMN `is_maker` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                    if (!connection.hasColumn("reactions", "xeddsa_signed")) {
                        connection.executeSQL(
                            "ALTER TABLE `reactions` ADD COLUMN `xeddsa_signed` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                    if (!connection.hasColumn("reactions", "ack_proof_status")) {
                        connection.executeSQL(
                            "ALTER TABLE `reactions` ADD COLUMN `ack_proof_status` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                }
            }

        /** Idempotent migration from schema 61 to 63. */
        internal val MIGRATION_61_63: Migration =
            object : Migration(61, 63) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    if (!connection.hasColumn("nodes", "soil_water_metrics")) {
                        connection.executeSQL(
                            "ALTER TABLE `nodes` ADD COLUMN `soil_water_metrics` BLOB NOT NULL DEFAULT x''",
                        )
                    }
                    if (!connection.hasColumn("device_hardware", "is_maker")) {
                        connection.executeSQL(
                            "ALTER TABLE `device_hardware` ADD COLUMN `is_maker` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                    if (!connection.hasColumn("reactions", "xeddsa_signed")) {
                        connection.executeSQL(
                            "ALTER TABLE `reactions` ADD COLUMN `xeddsa_signed` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                    if (!connection.hasColumn("reactions", "ack_proof_status")) {
                        connection.executeSQL(
                            "ALTER TABLE `reactions` ADD COLUMN `ack_proof_status` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                }
            }

        /**
         * Makes `discovered_node.snr` nullable and indexes `log.received_date`.
         *
         * Room's auto-migration for this step rebuilds `log` too: it copies every log row, `from_radio` blobs included,
         * and drops the parent table of `traceroute_node_position`, all inside the exclusive migration transaction.
         * Only `discovered_node` needs a rebuild, because SQLite cannot drop NOT NULL in place, so its statements below
         * are Room's generated copy-swap verbatim, and the log index is created in place.
         */
        internal val MIGRATION_63_64: Migration =
            object : Migration(63, 64) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    if (!connection.hasColumn("reactions", "xeddsa_signed")) {
                        connection.executeSQL(
                            "ALTER TABLE `reactions` ADD COLUMN `xeddsa_signed` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                    if (!connection.hasColumn("reactions", "ack_proof_status")) {
                        connection.executeSQL(
                            "ALTER TABLE `reactions` ADD COLUMN `ack_proof_status` INTEGER NOT NULL DEFAULT 0",
                        )
                    }
                    connection.executeSQL(
                        "CREATE TABLE IF NOT EXISTS `_new_discovered_node` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `preset_result_id` INTEGER NOT NULL, " +
                            "`node_num` INTEGER NOT NULL, `short_name` TEXT, `long_name` TEXT, " +
                            "`neighbor_type` TEXT NOT NULL DEFAULT 'direct', `latitude` REAL, `longitude` REAL, " +
                            "`distance_from_user` REAL, `hop_count` INTEGER NOT NULL DEFAULT 0, `snr` REAL, " +
                            "`rssi` INTEGER, `message_count` INTEGER NOT NULL DEFAULT 0, " +
                            "`sensor_packet_count` INTEGER NOT NULL DEFAULT 0, " +
                            "`is_infrastructure` INTEGER NOT NULL DEFAULT 0, " +
                            "FOREIGN KEY(`preset_result_id`) REFERENCES `discovery_preset_result`(`id`) " +
                            "ON UPDATE NO ACTION ON DELETE CASCADE )",
                    )
                    connection.executeSQL(
                        "INSERT INTO `_new_discovered_node` (`id`,`preset_result_id`,`node_num`,`short_name`," +
                            "`long_name`,`neighbor_type`,`latitude`,`longitude`,`distance_from_user`,`hop_count`," +
                            "`snr`,`rssi`,`message_count`,`sensor_packet_count`,`is_infrastructure`) " +
                            "SELECT `id`,`preset_result_id`,`node_num`,`short_name`,`long_name`,`neighbor_type`," +
                            "`latitude`,`longitude`,`distance_from_user`,`hop_count`,`snr`,`rssi`,`message_count`," +
                            "`sensor_packet_count`,`is_infrastructure` FROM `discovered_node`",
                    )
                    connection.executeSQL("DROP TABLE `discovered_node`")
                    connection.executeSQL("ALTER TABLE `_new_discovered_node` RENAME TO `discovered_node`")
                    connection.executeSQL(
                        "CREATE INDEX IF NOT EXISTS `index_discovered_node_preset_result_id` " +
                            "ON `discovered_node` (`preset_result_id`)",
                    )
                    connection.executeSQL(
                        "CREATE INDEX IF NOT EXISTS `index_discovered_node_node_num` ON `discovered_node` (`node_num`)",
                    )
                    check(!connection.returnsRows("PRAGMA foreign_key_check(`discovered_node`)")) {
                        "discovered_node has rows whose preset result does not exist"
                    }
                    connection.executeSQL(
                        "CREATE INDEX IF NOT EXISTS `index_log_received_date` ON `log` (`received_date`)",
                    )
                }
            }

        private suspend fun createMqttRootsCacheTable(connection: SQLiteConnection) {
            connection.executeSQL(
                "CREATE TABLE IF NOT EXISTS `mqtt_roots_cache` (" +
                    "`id` INTEGER NOT NULL, " +
                    "`roots_json` TEXT NOT NULL, " +
                    "PRIMARY KEY(`id`))",
            )
        }

        private suspend fun createAutomationTables(connection: SQLiteConnection) {
            connection.executeSQL(
                "CREATE TABLE IF NOT EXISTS `automation_rule` (" +
                    "`id` TEXT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`is_enabled` INTEGER NOT NULL DEFAULT 1, " +
                    "`trigger_json` TEXT NOT NULL, " +
                    "`conditions_json` TEXT NOT NULL DEFAULT '[]', " +
                    "`actions_json` TEXT NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`last_fired_at` INTEGER NOT NULL DEFAULT 0, " +
                    "`fire_count` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`id`))",
            )
            connection.executeSQL(
                "CREATE TABLE IF NOT EXISTS `automation_log` (" +
                    "`id` TEXT NOT NULL, " +
                    "`rule_id` TEXT NOT NULL, " +
                    "`timestamp` INTEGER NOT NULL, " +
                    "`success` INTEGER NOT NULL, " +
                    "`detail` TEXT NOT NULL, " +
                    "PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`rule_id`) REFERENCES `automation_rule`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            connection.executeSQL(
                "CREATE INDEX IF NOT EXISTS `index_automation_log_rule_id` ON `automation_log` (`rule_id`)",
            )
            connection.executeSQL(
                "CREATE INDEX IF NOT EXISTS `index_automation_log_timestamp` ON `automation_log` (`timestamp`)",
            )
        }

        private suspend fun createTopologyTables(connection: SQLiteConnection) {
            connection.executeSQL(
                "CREATE TABLE IF NOT EXISTS `topology_edge` (" +
                    "`node1` INTEGER NOT NULL, " +
                    "`node2` INTEGER NOT NULL, " +
                    "`best_snr` REAL NOT NULL, " +
                    "`best_rssi` INTEGER NOT NULL, " +
                    "`last_seen` INTEGER NOT NULL, " +
                    "`source` TEXT NOT NULL, " +
                    "PRIMARY KEY(`node1`, `node2`))",
            )
            connection.executeSQL("CREATE INDEX IF NOT EXISTS `index_topology_edge_node1` ON `topology_edge` (`node1`)")
            connection.executeSQL("CREATE INDEX IF NOT EXISTS `index_topology_edge_node2` ON `topology_edge` (`node2`)")
            connection.executeSQL(
                "CREATE INDEX IF NOT EXISTS `index_topology_edge_source` ON `topology_edge` (`source`)",
            )
        }

        private suspend fun ensurePacketPinnedMessage(connection: SQLiteConnection) {
            if (!connection.hasColumn("packet", "pinned_message")) {
                connection.executeSQL("ALTER TABLE `packet` ADD COLUMN `pinned_message` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Idempotent migration from schema 64 to 65.
         *
         * Ensures `mqtt_roots_cache`, `automation_rule`, `automation_log`, and `packet.pinned_message` exist.
         */
        internal val MIGRATION_64_65: Migration =
            object : Migration(64, 65) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    ensurePacketPinnedMessage(connection)
                }
            }

        /**
         * Idempotent migration from schema 65 to 66.
         *
         * Ensures all tables and columns introduced across 65-66 exist.
         */
        internal val MIGRATION_65_66: Migration =
            object : Migration(65, 66) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                }
            }

        /**
         * Idempotent migration from schema 66 to 67.
         *
         * Ensures all tables and columns introduced across 65-67 exist.
         */
        internal val MIGRATION_66_67: Migration =
            object : Migration(66, 67) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                }
            }

        /**
         * Idempotent migration from schema 67 to 68.
         *
         * Ensures `mqtt_roots_cache`, topology, automation, log indexes, and pinned_message exist.
         */
        internal val MIGRATION_67_68: Migration =
            object : Migration(67, 68) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureLogIndexes(connection)
                }
            }

        /** Direct idempotent skip migrations to schema 68. */
        internal val MIGRATION_64_68: Migration =
            object : Migration(64, 68) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                }
            }

        internal val MIGRATION_65_68: Migration =
            object : Migration(65, 68) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                }
            }

        internal val MIGRATION_66_68: Migration =
            object : Migration(66, 68) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                }
            }

        private suspend fun ensureNodeDisplayName(connection: SQLiteConnection) {
            if (!connection.hasColumn("nodes", "display_name")) {
                connection.executeSQL("ALTER TABLE `nodes` ADD COLUMN `display_name` TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Idempotent migration from schema 68 to 69.
         *
         * Ensures `nodes.display_name` exists.
         */
        internal val MIGRATION_68_69: Migration =
            object : Migration(68, 69) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                }
            }

        internal val MIGRATION_64_69: Migration =
            object : Migration(64, 69) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                }
            }

        internal val MIGRATION_65_69: Migration =
            object : Migration(65, 69) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                }
            }

        internal val MIGRATION_66_69: Migration =
            object : Migration(66, 69) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                }
            }

        internal val MIGRATION_67_69: Migration =
            object : Migration(67, 69) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                }
            }

        private suspend fun ensureReactionsMqttColumns(connection: SQLiteConnection) {
            if (!connection.hasColumn("reactions", "via_mqtt")) {
                connection.executeSQL("ALTER TABLE `reactions` ADD COLUMN `via_mqtt` INTEGER NOT NULL DEFAULT 0")
            }
            if (!connection.hasColumn("reactions", "transport_mechanism")) {
                connection.executeSQL("ALTER TABLE `reactions` ADD COLUMN `transport_mechanism` INTEGER DEFAULT NULL")
            }
        }

        /**
         * Idempotent migration from schema 69 to 70.
         *
         * Ensures `reactions.via_mqtt` and `reactions.transport_mechanism` exist.
         */
        internal val MIGRATION_69_70: Migration =
            object : Migration(69, 70) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                }
            }

        internal val MIGRATION_68_70: Migration =
            object : Migration(68, 70) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                }
            }

        internal val MIGRATION_67_70: Migration =
            object : Migration(67, 70) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                }
            }

        internal val MIGRATION_66_70: Migration =
            object : Migration(66, 70) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                }
            }

        internal val MIGRATION_65_70: Migration =
            object : Migration(65, 70) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                }
            }

        internal val MIGRATION_64_70: Migration =
            object : Migration(64, 70) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                }
            }

        private suspend fun createSignalSurveyTables(connection: SQLiteConnection) {
            connection.executeSQL(
                "CREATE TABLE IF NOT EXISTS `signal_survey_session` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`started_at` INTEGER NOT NULL, " +
                    "`ended_at` INTEGER, " +
                    "`modem_preset` TEXT)",
            )
            connection.executeSQL(
                "CREATE TABLE IF NOT EXISTS `signal_sample` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`session_id` INTEGER NOT NULL, " +
                    "`time` INTEGER NOT NULL, " +
                    "`latitude` REAL NOT NULL, " +
                    "`longitude` REAL NOT NULL, " +
                    "`accuracy_m` REAL, " +
                    "`from_num` INTEGER NOT NULL, " +
                    "`rssi` INTEGER NOT NULL, " +
                    "`snr` REAL, " +
                    "`direct` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`session_id`) REFERENCES `signal_survey_session`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            connection.executeSQL(
                "CREATE INDEX IF NOT EXISTS `index_signal_sample_session_id` ON `signal_sample` (`session_id`)",
            )
        }

        private suspend fun ensureLogIndexes(connection: SQLiteConnection) {
            connection.executeSQL(
                "CREATE INDEX IF NOT EXISTS `index_log_from_num_port_num_received_date` " +
                    "ON `log` (`from_num`, `port_num`, `received_date`)",
            )
            connection.executeSQL(
                "CREATE INDEX IF NOT EXISTS `index_log_type_received_date` ON `log` (`type`, `received_date`)",
            )
        }

        /**
         * Idempotent migration from schema 70 to 71.
         *
         * Ensures all tables and columns exist, plus `signal_survey_session`, `signal_sample`, and log indexes.
         */
        internal val MIGRATION_70_71: Migration =
            object : Migration(70, 71) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                    createSignalSurveyTables(connection)
                    ensureLogIndexes(connection)
                }
            }

        internal val MIGRATION_69_71: Migration =
            object : Migration(69, 71) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                    createSignalSurveyTables(connection)
                    ensureLogIndexes(connection)
                }
            }

        internal val MIGRATION_68_71: Migration =
            object : Migration(68, 71) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                    createSignalSurveyTables(connection)
                    ensureLogIndexes(connection)
                }
            }

        internal val MIGRATION_67_71: Migration =
            object : Migration(67, 71) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                    createSignalSurveyTables(connection)
                    ensureLogIndexes(connection)
                }
            }

        internal val MIGRATION_64_71: Migration =
            object : Migration(64, 71) {
                override suspend fun migrate(connection: SQLiteConnection) {
                    createMqttRootsCacheTable(connection)
                    createAutomationTables(connection)
                    createTopologyTables(connection)
                    ensurePacketPinnedMessage(connection)
                    ensureNodeDisplayName(connection)
                    ensureReactionsMqttColumns(connection)
                    createSignalSurveyTables(connection)
                    ensureLogIndexes(connection)
                }
            }

        /**
         * Adds which connection wrote a log row (`rx_session` and the log's session columns). Written by hand because
         * `log` must only gain columns: it is the largest table, and a rebuild would renumber the rowids cursors use.
         */
        internal val MIGRATION_73_74: Migration =
            object : Migration(73, 74) {
                override suspend fun migrate(connection: SQLiteConnection) = connection.addLogSessions()
            }

        private suspend fun SQLiteConnection.addLogSessions() {
            executeSQL(
                "CREATE TABLE IF NOT EXISTS `rx_session` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`started_at` INTEGER NOT NULL, `link` TEXT, `my_node_num` INTEGER NOT NULL, " +
                    "`firmware_version` TEXT, `app_version` TEXT NOT NULL)",
            )
            executeSQL("CREATE INDEX IF NOT EXISTS `index_rx_session_started_at` ON `rx_session` (`started_at`)")
            executeSQL("ALTER TABLE `log` ADD COLUMN `session_id` INTEGER")
            executeSQL("ALTER TABLE `log` ADD COLUMN `sequence` INTEGER")
            executeSQL("ALTER TABLE `log` ADD COLUMN `rx_time` INTEGER")
        }

        /**
         * Configures a [RoomDatabase.Builder] with standard settings for this project.
         *
         * A file database keeps Room's default pool: one writer and several readers in WAL, so the query every observed
         * Flow re-runs after a write reads beside the next write instead of ahead of it on one connection. A reader
         * pool that stops serving surfaces as a `DbFlowStalledException`, which [DatabaseManager] recovers by replacing
         * the pool. Room serves an in-memory database (tests) from a single connection whatever is set here.
         */
        fun <T : RoomDatabase> RoomDatabase.Builder<T>.configureCommon(): RoomDatabase.Builder<T> =
            this.fallbackToDestructiveMigration(dropAllTables = false)
                .addMigrations(
                    MIGRATION_52_53,
                    MIGRATION_58_59,
                    MIGRATION_58_60,
                    MIGRATION_59_60,
                    MIGRATION_61_62,
                    MIGRATION_62_63,
                    MIGRATION_61_63,
                    MIGRATION_63_64,
                    MIGRATION_64_65,
                    MIGRATION_64_68,
                    MIGRATION_65_66,
                    MIGRATION_65_68,
                    MIGRATION_65_69,
                    MIGRATION_66_67,
                    MIGRATION_66_68,
                    MIGRATION_66_69,
                    MIGRATION_67_68,
                    MIGRATION_67_69,
                    MIGRATION_68_69,
                    MIGRATION_64_69,
                    MIGRATION_64_70,
                    MIGRATION_65_70,
                    MIGRATION_66_70,
                    MIGRATION_67_70,
                    MIGRATION_68_70,
                    MIGRATION_69_70,
                    MIGRATION_64_71,
                    MIGRATION_67_71,
                    MIGRATION_68_71,
                    MIGRATION_69_71,
                    MIGRATION_70_71,
                    MIGRATION_73_74,
                )
                .setConnectionPoolTimeout(ROOM_POOL_ACQUIRE_TIMEOUT)
                .setQueryCoroutineContext(ioDispatcher)
    }
}

@DeleteTable(tableName = "NodeInfo")
@DeleteTable(tableName = "MyNodeInfo")
object AutoMigration12to13 : AutoMigrationSpec

@DeleteColumn(tableName = "packet", columnName = "reply_id")
object AutoMigration29to30 : AutoMigrationSpec

@DeleteColumn(tableName = "packet", columnName = "retry_count")
@DeleteColumn(tableName = "reactions", columnName = "retry_count")
object AutoMigration33to34 : AutoMigrationSpec

@DeleteColumn(tableName = "packet", columnName = "retry_count")
@DeleteColumn(tableName = "reactions", columnName = "retry_count")
object AutoMigration34to35 : AutoMigrationSpec

/** Device links moved from the bundled `urls.json` to the resolved API; `original_url` is no longer stored. */
@DeleteColumn(tableName = "device_link", columnName = "original_url")
object AutoMigration42to43 : AutoMigrationSpec

/**
 * `my_node` keeps only what the app reads; the update flags, packet counter, message timeout and channel count had
 * none.
 */
@DeleteColumn(tableName = "my_node", columnName = "couldUpdate")
@DeleteColumn(tableName = "my_node", columnName = "shouldUpdate")
@DeleteColumn(tableName = "my_node", columnName = "currentPacketId")
@DeleteColumn(tableName = "my_node", columnName = "messageTimeoutMsec")
@DeleteColumn(tableName = "my_node", columnName = "maxChannels")
object AutoMigration71to72 : AutoMigrationSpec

/**
 * Each nRF52840 board's SoftDevice moved from the quirks document onto its `device_hardware` row. Rows cached before
 * this have no `soft_device`; they stay for lookups but are marked stale so the next one refreshes them, and Android
 * reseeds them from its bundled catalog first (`DeviceHardwareRepositoryImpl.ensureSeeded`).
 */
@DeleteColumn(tableName = "bootloader_ota_quirks_cache", columnName = "soft_device_variants_json")
object AutoMigration72to73 : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection.executeSQL("UPDATE `device_hardware` SET `last_updated` = 0")
    }
}
