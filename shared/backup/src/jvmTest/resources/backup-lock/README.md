# The stored encryption settings of a phone (#195, #325)

`backup.locks`: written once, on 2026-12-31, by `StoredBackupEncryption` as it is in Lattice 0.6.0, and never changed since. At the strength a phone uses (scrypt 2^17), so opening it takes the tests a few seconds. Password `correct horse battery staple`, recovery code `7K3M-9QXT-2VBH-WN5R-C8JD-P4GF`, on since 2026-12-21 and checked on 2026-12-25 (10:00 UTC). A phone with encryption on holds a file like it, and one that can't be read stops its backups, so it must open in every later version.

A later format gets its own file beside this one. This one is never written again.
