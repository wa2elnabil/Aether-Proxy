# tun2socks native libraries are fetched, not vendored

The four `libhev-socks5-tunnel.so` files are intentionally not committed.

From the repository root:

```bash
./scripts/fetch-native-libs.sh
```

This downloads the pinned hev-socks5-tunnel 2.20.0 AAR and extracts the four
ABIs. Use `--from-source` to build hev with the Android NDK (API 21).

The Java JNI declaration lives at `app/src/main/java/hev/htproxy/TProxyService.java`.
