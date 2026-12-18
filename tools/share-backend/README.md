# Aether share server

Kode share 6 digit butuh penyimpanan di server, jadi launcher tidak bisa membuatnya sendiri.
Skrip kecil ini cukup di-deploy sekali di Cloudflare Workers (tier gratis).

1. Buat KV namespace bernama `PACKS` di dashboard Cloudflare.
2. Buat Worker baru, tempel isi `worker.js`.
3. Di Settings Worker > Bindings, tambahkan KV namespace dengan variable name `PACKS`.
4. Deploy, lalu salin URL Worker (mis. `https://aether-share.namamu.workers.dev`).
5. Di Aether: Mods > Modpack > Server share, tempel URL itu dan simpan.

Pack lewat kode hanya membawa mod yang ada di Modrinth + config teks (maks 5 MB).
Untuk pack dengan jar buatan sendiri, ekspor sebagai file `.aetherpack`.
