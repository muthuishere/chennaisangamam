//usr/bin/true; cd "$(dirname "$0")" && exec jbang "$(basename "$0")" "$@"
//SOURCES lib/Agent.java
class StartAct1 {
    public static void main(String[] args) throws Exception {
        Agent.sideBySide("act1", "act1.tmuxp.yaml");   // two empty panes, left and right; resumes if already open
    }
}
