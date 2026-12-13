# Backup format, version 1

A backup is a ZIP file.

| Entry | Contents |
|---|---|
| `manifest.json` | `format` (`notestudio-backup`), `version`, `encrypted`, `dataSha256`; when encrypted also `salt` (Base64) and `iterations`. Never encrypted. |
| `data.json` | `folders` and `notes`, including checklist items, tags, reminder and attachment details. Notes in the trash are included. |
| `files/<attachment id>` | The bytes of one photo, recording or drawing picture. Drawing strokes are inside `data.json`. |

## Encryption

With a password, every entry except the manifest is AES-256-GCM: a 12 byte IV followed by the sealed bytes and tag. The entry name is the additional authenticated data. The key is PBKDF2-HMAC-SHA256 of the password with `salt` and `iterations`.

A password is required when the library holds private notes. They are written decrypted inside the encrypted entries, because the key on the phone cannot leave it. On restore they are encrypted again with that phone's key.

## Restore rules

- The whole file is checked first: format, version, password, checksums of `data.json` and of every attachment. Nothing is written when a check fails.
- A newer `version` is refused.
- A note that is not on the phone is added.
- A note with the same ID and the same content is skipped.
- A note with the same ID and different content is added as a copy, titled "… (restored)". Existing notes are never overwritten.
- An existing folder keeps its own name and look. Tags are matched by name.
- Private notes need a PIN to be set on the phone before restoring.
- File names are generated on restore; none are taken from the backup.
