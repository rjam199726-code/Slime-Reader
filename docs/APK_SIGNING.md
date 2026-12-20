# Slime Reader APK signing

Slime Reader APKs must keep the same application ID and signing key for Android to install future versions as updates.

## Create the persistent signing key (Windows)

1. Keep this key somewhere safe. Losing it means future APKs cannot update installations signed with it.
2. Open PowerShell in a folder where you want to store the key.
3. Run the command below, replacing the example passwords with your own strong passwords:

```powershell
keytool -genkeypair -v -keystore slime-reader-release.jks -storetype JKS -keyalg RSA -keysize 2048 -validity 10000 -alias slime-reader -storepass "REPLACE_WITH_A_STRONG_STORE_PASSWORD" -keypass "REPLACE_WITH_A_STRONG_KEY_PASSWORD" -dname "CN=Slime Reader, OU=Android, O=Slime Reader, L=Calumet City, ST=Illinois, C=US"
```

4. Convert the keystore to Base64 and copy it:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes(".\slime-reader-release.jks")) | Set-Clipboard
```

## Add GitHub Actions secrets

Open the repository's **Settings → Secrets and variables → Actions → New repository secret** and add these four secrets:

| Secret name | Value |
|---|---|
| `SLIME_KEYSTORE_BASE64` | The Base64 text copied in PowerShell |
| `SLIME_KEYSTORE_PASSWORD` | The store password chosen above |
| `SLIME_KEY_ALIAS` | `slime-reader` |
| `SLIME_KEY_PASSWORD` | The key password chosen above |

Never commit the keystore or passwords to the repository. Keep an encrypted offline backup of the `.jks` file.

## Important one-time transition

Earlier test APKs were built with GitHub-hosted runner debug signing. Those runners do not provide a persistent signing identity. The first APK signed with this new permanent key will therefore not install over an older test APK signed with a different key. Android will require the old app to be uninstalled before the new one can be installed. **Uninstalling deletes Slime Reader's private app data.** Alpha 1.16 adds a database backup/restore feature, but older installed builds do not contain that feature; if you want to preserve data from an older build, it must be exported by another supported method before uninstalling. If the old data is not needed, uninstall the old app and install the first permanent-key APK. Once the permanent-key APK is installed, later APKs signed with the same key and a higher version code will install as normal updates.
