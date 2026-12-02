import os, secrets, subprocess, pathlib, sys
home = pathlib.Path.home()
d = home / ".sk-keys"
d.mkdir(mode=0o700, exist_ok=True)
ks = d / "sk-upload.jks"
pw_file = d / "sk-upload.pass"
if ks.exists():
    print("existing keystore found; not overwriting:", ks); sys.exit(1)
pw = secrets.token_urlsafe(32)
subprocess.run(["keytool","-genkeypair","-v","-keystore",str(ks),"-storetype","PKCS12",
  "-alias","sk-upload","-keyalg","RSA","-keysize","4096","-validity","10000",
  "-dname","CN=SK Player Upload, OU=Release, O=SK Player, C=IN",
  "-storepass",pw,"-keypass",pw], check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
pw_file.write_text(pw, encoding="utf-8"); os.chmod(pw_file, 0o600); os.chmod(ks, 0o600)
print("keystore:", ks)
print("password file (0600):", pw_file)
