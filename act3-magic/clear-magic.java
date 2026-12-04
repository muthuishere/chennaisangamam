///usr/bin/env jbang "$0" "$@" ; exit $?
class ClearMagic {
    public static void main(String[] args) {
        System.out.print("\033[3J\033[H\033[2J");
    }
}
