#!/bin/bash

bnTagDir="$(pwd)"

JAVA_OPTS=$(envsubst < java_opts.txt | tr '\\' '/' | sed 's|C:|/c|g')
CLASSPATH=$(envsubst < classpath.txt | tr '\\' '/' | sed 's|C:|/c|g')
export CLASSPATH
export JAVA_OPTS
echo "$bnTagDir"
cd $ORACLE_HOME/osb/tools/configjar/

sh configjar.sh -settingsfile $bnTagDir/export-resource.xml