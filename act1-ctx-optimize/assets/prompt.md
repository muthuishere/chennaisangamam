Implement the configurable maximum JSON nesting depth feature specified in {SPEC} and review the attached diagram {DIAGRAM}. Read both first.
Add GsonBuilder.setMaxNestingDepth(int) (chainable, IllegalArgumentException if < 1, default unlimited, kept by gson.newBuilder()); reading beyond the limit throws JsonSyntaxException mentioning nesting; writing beyond it throws a JsonParseException.
Document it in UserGuide.md and add tests.
Check that it compiles with bash $EXP_TOOLS/build.sh . (no Maven installed).
Then run the full test suite with bash $EXP_TOOLS/test.sh . and if anything fails, fix it and run the tests again until they all pass.
Do not modify build files or commit.
Work fast: as few turns as possible, batch edits, read only the lines you need.
