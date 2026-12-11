#!/bin/bash

PWD=$(pwd)

JAVA_OPTS=$(envsubst < java_opts.txt | tr '\\' '/' | sed 's|C:|/c|g')
CLASSPATH=$(envsubst < classpath.txt | tr '\\' '/' | sed 's|C:|/c|g')
export CLASSPATH
export JAVA_OPTS

cd $ORACLE_HOME/osb/tools/configjar/

sh configjar.sh -settingsfile $PWD/export-resource.xml