#!/usr/bin/env bash
# Maven Central refuses GitHub's shared runners now and then (HTTP 429): use Google's mirror and wait longer between tries.
set -euo pipefail
mkdir -p ~/.gradle/init.d
cp "$(dirname "$0")/maven-central-mirror.init.gradle.kts" ~/.gradle/init.d/
{ echo "systemProp.org.gradle.internal.repository.max.tentatives=7"; echo "systemProp.org.gradle.internal.repository.initial.backoff=1000"; } >> ~/.gradle/gradle.properties
