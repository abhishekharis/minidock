# minidock manual verification runbook

> **STATUS: NOT EXECUTED.** This runbook was written but has never been run. The automated test suite
> deliberately uses fakes (temp-dir cgroups, a fake `ProcessLauncher`, argv-only checks for `unshare`/`chroot`),
> so nothing in the repo proves that real namespace and cgroup isolation works. These steps are the only
> proof, and they **require a rooted Linux host with cgroups v2 mounted** (not macOS, not an unprivileged
> container). Record real output next to each step when you run it.

Prerequisites on the host: `util-linux` (`unshare`), `chroot`, JDK 21, `curl`, kernel with cgroups v2
(unified hierarchy). Run everything from the `minidock/` directory unless stated.

## 1. Extract a minimal rootfs

```bash
mkdir -p /tmp/minidock-rootfs
curl -fsSL -o /tmp/alpine-minirootfs.tar.gz \
  https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/x86_64/alpine-minirootfs-3.20.3-x86_64.tar.gz
sudo tar -xzf /tmp/alpine-minirootfs.tar.gz -C /tmp/minidock-rootfs
ls /tmp/minidock-rootfs/bin/sh
```

(Pick the current minirootfs filename/arch from https://alpinelinux.org/downloads/ if the URL above has moved.)
Expected: `/tmp/minidock-rootfs/bin/sh` exists.

## 2. Confirm cgroups v2 and prepare the cgroup subtree

```bash
cat /sys/fs/cgroup/cgroup.controllers          # must list cpu and memory
stat -fc %T /sys/fs/cgroup                      # must print: cgroup2fs
sudo mkdir -p /sys/fs/cgroup/minidock
echo "+cpu +memory" | sudo tee /sys/fs/cgroup/cgroup.subtree_control
echo "+cpu +memory" | sudo tee /sys/fs/cgroup/minidock/cgroup.subtree_control
sudo mkdir -p /var/log/minidock
```

Without the two `subtree_control` writes, per-container `cpu.max` / `memory.max` files will not exist and limits
cannot be applied. (Note: with the "no internal processes" rule, `/sys/fs/cgroup/minidock` must hold no processes
itself; minidock only places processes in per-container child groups.)

## 3. Run minidock-api as root

```bash
sudo ./gradlew :minidock-api:bootRun
```

Defaults: cgroup root `/sys/fs/cgroup/minidock`, log dir `/var/log/minidock` (override with
`--minidock.cgroup-root=...` / `--minidock.log-dir=...`). Expected: Spring Boot starts on port 8080, bound to `127.0.0.1` only (`server.address` in `application.properties`; the API is unauthenticated and runs as root, so do not expose it).

## 4. Start a container

In another shell:

```bash
curl -s -X POST localhost:8080/containers -H 'Content-Type: application/json' -d '{
  "id":"demo",
  "command":["/bin/sh","-c","hostname; ps aux; sleep 100"],
  "rootfs":"/tmp/minidock-rootfs"}'
curl -s -X POST localhost:8080/containers/demo/start
curl -s localhost:8080/containers/demo/logs
```

Equivalent via the CLI (from `minidock/`; `MINIDOCK_URL` defaults to `http://localhost:8080`):

```bash
./gradlew :minidock-cli:run --args='run demo2 /tmp/minidock-rootfs -- /bin/sh -c "hostname; ps aux; sleep 100"'
```

Expected: HTTP 201 then status `RUNNING` with a non-zero `pid`.

## 5. Verify PID and UTS namespace isolation

```bash
PID=$(curl -s localhost:8080/containers/demo | sed -E 's/.*"pid":([0-9]+).*/\1/')
sudo cat /proc/$PID/status | head -n 10
hostname
curl -s localhost:8080/containers/demo/logs
```

Expected, in the logs output: the container's `ps aux` lists only its own few processes (PID 1 is the
`sh`/`sleep`, not the host's init/systemd). `unshare --uts` starts with a copy of the host's hostname, so to
prove UTS isolation, change it inside the container: run a container with
`/bin/sh -c "hostname isolated; hostname; sleep 100"`, confirm its logs print `isolated`, and confirm that
`hostname` on the host is unchanged. Also compare namespaces: `$PID` is the `unshare` parent, which stays in the host namespace; find the namespaced child with
`CHILD=$(pgrep -P $PID)` and check that `sudo readlink /proc/$CHILD/ns/pid` differs from `readlink /proc/1/ns/pid`.

## 6. Verify memory limit enforcement (OOM kill)

```bash
curl -s -X POST localhost:8080/containers -H 'Content-Type: application/json' -d '{
  "id":"oom","rootfs":"/tmp/minidock-rootfs","memoryLimitBytes":16777216,
  "command":["/bin/sh","-c","x=$(head -c 100000000 /dev/zero | tr \"\\0\" a); sleep 5"]}'
curl -s -X POST localhost:8080/containers/oom/start
sleep 3
cat /sys/fs/cgroup/minidock/oom/memory.events        # expect oom_kill >= 1
curl -s localhost:8080/containers/oom/logs
```

Expected: `memory.max` is `16777216`, `memory.events` shows `oom_kill` greater than 0. The process joins its cgroup via a shell wrapper before `exec`, so even a workload that allocates immediately is accounted and limited (no `sleep 1;` workaround needed). `stop` also kills the whole process tree (descendants plus `cgroup.kill`).

## 7. Remove and verify cgroup cleanup

```bash
curl -s -X POST localhost:8080/containers/demo/stop
curl -s -o /dev/null -w '%{http_code}\n' -X DELETE localhost:8080/containers/demo   # expect 204
ls /sys/fs/cgroup/minidock/                                                         # demo must be gone
```

Also check that deleting a still-running container returns `409` (start another one, `DELETE` without stopping),
and that after `stop` + `rm` for every container `ls /sys/fs/cgroup/minidock/` is empty. Via the CLI:
`./gradlew :minidock-cli:run --args='rm demo2'`.

## Cleanup

```bash
sudo rmdir /sys/fs/cgroup/minidock 2>/dev/null
sudo rm -rf /tmp/minidock-rootfs /tmp/alpine-minirootfs.tar.gz
```

## Results

Record date, kernel (`uname -r`), distro, and the observed output of steps 1 to 7 here when executed.
Not yet executed.
