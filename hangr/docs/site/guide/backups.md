# Backups

A backup is one `.hangr` file with your clothes, photos, outfits, journal and settings. Hangr doesn't make backups by itself, so make one now and then, and always before an update.

## Make a backup

1. Open **Settings → Backup & Restore**.
2. Tap **Export backup** and choose where to save it.

!!! warning
    The file isn't encrypted. Anyone who has it can see your clothes, photos and journal. Keep it somewhere only you can open.

API keys aren't in it. **Backups made with 0.11.0 or older can hold your Google weather key,** if you entered one. Don't share those.

## Restore a backup

Restoring replaces **everything** in Hangr with what's in the file.

1. Open **Settings → Backup & Restore**.
2. Tap **Restore from backup**, choose the file, and confirm.
3. Tap **Restart now**.

Hangr checks the file first. If something is wrong with it, nothing changes. If the phone turns off halfway, Hangr finishes the restore the next time you open it.

API keys already on this phone stay. On a new phone, enter them again.

## Move to a new phone

1. Make a backup on the old phone and copy the file to the new one.
2. [Install Hangr](install.md) there and restore the file.

## Android's own backup

If your phone backs up to Google, Android can also save your wardrobe to your Google account, without your API keys and your weather settings. It has a size limit, so don't rely on it for a closet with many photos. You can turn it off in your phone's settings.
