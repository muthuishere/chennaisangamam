Implement the configurable maximum JSON nesting depth feature specified in {SPEC} and review the attached diagram {DIAGRAM}. Read both first.
Add GsonBuilder.setMaxNestingDepth(int) (chainable, IllegalArgumentException if < 1, default unlimited, kept by gson.newBuilder()); reading beyond the limit throws JsonSyntaxException mentioning nesting; writing beyond it throws a JsonParseException.
Document it in UserGuide.md and add tests.
Compile and verify with bash $EXP_TOOLS/build.sh . (no Maven installed). Do not modify build files or commit.
