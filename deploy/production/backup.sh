#!/bin/sh
# Saves the database to /backups and deletes backups older than 14 days. Runs in the "backup" service.
set -e
umask 077
file=/backups/intermond-$(date +%Y-%m-%d-%H%M%S).dump
pg_dump -Fc -f "$file.part"
mv "$file.part" "$file"
find /backups -name 'intermond-*.dump*' -mtime +14 -delete
echo "Saved $file"
