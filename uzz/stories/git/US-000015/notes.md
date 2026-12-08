# git/US-000015 — implementation notes

* URLs of the remote are checked before connecting (`pushurl` and `insteadOf` included); a `TransportConfigCallback` re-checks the URL of each connection.
* The remote argument must be the name of a configured remote, so a URL cannot be passed in its place.
* Tests use `GitHttpsServer`: JDK `HttpsServer` on loopback with JGit `UploadPack`/`ReceivePack` and a certificate generated with `keytool`. No extra dependency.
