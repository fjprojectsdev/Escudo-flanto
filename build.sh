#!/usr/bin/env bash
# Build do Escudo Flanto sem Gradle: javac + d8 + aapt2 + zipalign + apksigner.
# Requer: JDK 17 e Android SDK com platforms;android-34 e build-tools;34.0.0
#
# Assinatura (nenhuma senha fica neste repositorio):
#   export ESCUDO_KEYSTORE=/caminho/para/sua.keystore
#   export ESCUDO_KEYSTORE_PASSWORD='sua-senha'
#   export ESCUDO_KEY_ALIAS=escudo            # opcional, padrao: escudo
#   export ESCUDO_KEY_PASSWORD='sua-senha'    # opcional, padrao: a do keystore
# Sem keystore proprio, gere um de desenvolvimento (NAO atualiza o APK oficial):
#   ESCUDO_DEV_KEYSTORE=1 ESCUDO_KEYSTORE_PASSWORD='troque-isto' ./build.sh
# Sem nenhuma das opcoes acima, o script gera build/unsigned.apk e avisa.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/android-sdk}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-34/android.jar"
OUT=build
rm -rf "$OUT" && mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/gen" "$OUT/test-classes"

echo "== testes da logica =="
javac -encoding UTF-8 -d "$OUT/test-classes" \
  app/src/main/java/br/flanto/escudo/Rules.java test/RulesTest.java
java -cp "$OUT/test-classes" br.flanto.escudo.RulesTest

echo "== recursos =="
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  --java "$OUT/gen" \
  --min-sdk-version 29 --target-sdk-version 34 --version-code 14 --version-name 3.1 \
  "$OUT/res.zip"

echo "== compilar app =="
javac -encoding UTF-8 -source 8 -target 8 -classpath "$JAR" -d "$OUT/classes" \
  app/src/main/java/br/flanto/escudo/*.java "$OUT/gen/br/flanto/escudo/R.java"

echo "== dex =="
"$BT/d8" --lib "$JAR" --min-api 29 --output "$OUT/dex" "$OUT"/classes/br/flanto/escudo/*.class

echo "== empacotar =="
(cd "$OUT/dex" && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

KEYSTORE="${ESCUDO_KEYSTORE:-escudo.keystore}"
ALIAS="${ESCUDO_KEY_ALIAS:-escudo}"
if [ ! -f "$KEYSTORE" ] && [ "${ESCUDO_DEV_KEYSTORE:-0}" = "1" ]; then
  : "${ESCUDO_KEYSTORE_PASSWORD:?defina ESCUDO_KEYSTORE_PASSWORD para gerar o keystore de desenvolvimento}"
  keytool -genkeypair -keystore "$KEYSTORE" -alias "$ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$ESCUDO_KEYSTORE_PASSWORD" \
    -keypass "${ESCUDO_KEY_PASSWORD:-$ESCUDO_KEYSTORE_PASSWORD}" \
    -dname "CN=Escudo Flanto Dev, O=Flanto, C=BR" >/dev/null 2>&1
  echo "keystore de desenvolvimento criado em $KEYSTORE (guarde fora do Git)"
fi

if [ -f "$KEYSTORE" ]; then
  : "${ESCUDO_KEYSTORE_PASSWORD:?defina ESCUDO_KEYSTORE_PASSWORD para assinar}"
  "$BT/apksigner" sign --ks "$KEYSTORE" \
    --ks-pass "pass:$ESCUDO_KEYSTORE_PASSWORD" \
    --key-pass "pass:${ESCUDO_KEY_PASSWORD:-$ESCUDO_KEYSTORE_PASSWORD}" \
    --ks-key-alias "$ALIAS" \
    --out EscudoFlanto.apk "$OUT/aligned.apk"
  "$BT/apksigner" verify EscudoFlanto.apk
  ls -lh EscudoFlanto.apk
else
  echo "AVISO: sem keystore, APK nao assinado em $OUT/aligned.apk"
  echo "Defina ESCUDO_KEYSTORE e ESCUDO_KEYSTORE_PASSWORD, ou use ESCUDO_DEV_KEYSTORE=1."
fi
