///usr/bin/env jbang "$0" "$@" ; exit $?
//DEPS junit:junit:4.13.2
//DEPS com.google.truth:truth:1.4.4
//DEPS com.google.guava:guava-testlib:33.3.1-jre
// Only used to resolve the test classpath: jbang info classpath Deps.java
class Deps { public static void main(String[] a) {} }
