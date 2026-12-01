#!/usr/bin/env bash
# 生成 release 签名文件（不入库，见 .gitignore 的 keystore/ 规则）。
#
# 用法：
#   ./scripts/gen_release_keystore.sh                # 随机密码，写入 keystore/release.env
#   RELEASE_STORE_PASSWORD=xxx RELEASE_KEY_ALIAS=yyy ./scripts/gen_release_keystore.sh
#
# 生成的产物：
#   keystore/release.keystore  私钥库，务必自行备份，一旦用于发版不可更换
#   keystore/release.env       构建时读取的密码配置
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
KS_DIR="$ROOT_DIR/keystore"
KS_FILE="$KS_DIR/release.keystore"
ENV_FILE="$KS_DIR/release.env"

if [[ -f "$KS_FILE" ]]; then
  echo "已存在 $KS_FILE，跳过生成。如需重建请先手动备份并删除该文件。" >&2
  exit 1
fi

mkdir -p "$KS_DIR"

# 不依赖 openssl（部分 Intel Homebrew 环境在 Apple Silicon 上无法执行）。
random_pass() {
  # 用 od 转十六进制后截断，避免 tr|head 触发 SIGPIPE 被 pipefail 判为失败。
  local raw
  raw="$(dd if=/dev/urandom bs=32 count=1 2>/dev/null | od -An -tx1 | tr -d ' \n')"
  printf '%s' "${raw:0:24}"
}

STORE_PASS="${RELEASE_STORE_PASSWORD:-$(random_pass)}"
ALIAS="${RELEASE_KEY_ALIAS:-wiliwili}"
KEY_PASS="${RELEASE_KEY_PASSWORD:-$STORE_PASS}"

keytool -genkeypair -v \
  -keystore "$KS_FILE" \
  -alias "$ALIAS" \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass "$STORE_PASS" -keypass "$KEY_PASS" \
  -dname "CN=wiliwili, OU=Android, O=wiliwili, L=Unknown, ST=Unknown, C=CN"

cat > "$ENV_FILE" <<EOF
# 由 scripts/gen_release_keystore.sh 生成，请勿提交到版本库
RELEASE_STORE_PASSWORD=$STORE_PASS
RELEASE_KEY_ALIAS=$ALIAS
RELEASE_KEY_PASSWORD=$KEY_PASS
EOF
chmod 600 "$ENV_FILE" "$KS_FILE"

echo
echo "已生成："
echo "  $KS_FILE"
echo "  $ENV_FILE   （权限 600，已加入 .gitignore）"
echo
echo "请立即备份上述两个文件；release key 泄露或丢失都会导致后续版本无法覆盖升级。"
