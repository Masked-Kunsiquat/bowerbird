package com.lattice.core.data.backup

import shared.backup.LockedBackup
import shared.backup.LockedBackupFormat

/** Lattice's encrypted backups (#195). **The name never changes**: every encrypted backup made since 0.5.0 starts with it. */
val latticeBackupFormat = LockedBackupFormat(
    name = "lattice-encrypted-backup",
    readMe = """
        This is an encrypted backup of a Lattice journal.

        To restore it, choose this file in Lattice: Settings, then Backup & restore. Lattice asks
        for the password or the recovery code.

        To open it without Lattice, unzip it and get the free program "age", version 1.3 or newer
        (some Linux systems ship an older one): https://github.com/FiloSottile/age

            age -d -i ${LockedBackup.PASSWORD} -o backup.zip ${LockedBackup.DATA}

        It asks for the password. If you have the recovery code instead, use ${LockedBackup.RECOVERY_CODE}
        and type the code in capitals, with its dashes. backup.zip is then an ordinary Lattice
        backup, no longer encrypted: keep it somewhere private, or delete it when you are done.

        Nobody can open this file without the password or the recovery code.
    """.trimIndent(),
)
