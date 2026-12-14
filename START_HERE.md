# Start here
For building, running and demonstrating the application, see README.md. This page only explains how to resume work with Claude Code.

This folder is the **Spring Boot REST copy** of the course waitlist assessment. The original plain Java build lives in a separate folder and must stay untouched.

1. Open a terminal in this folder. Check `java -version` (JDK 17 needed; set `JAVA_HOME=$(/usr/libexec/java_home -v 17)` if the default is newer) and `mvn -version`.
2. Run `claude` in this folder with normal permission prompts.
3. Open the same folder in IntelliJ IDEA as a Maven project (see README.md).

## Resume prompt
Read CLAUDE.md and docs/HANDOVER.md, inspect the actual code and test results, and resume the next unfinished step. Preserve confirmed decisions and record actual changes and verification.

## History
The plain Java build was started with a "First prompt" that read all planning documents, reviewed two open decisions and implemented the fallback in increments. The Spring Boot extension was started with the prompt recorded in docs/AI_USAGE.md ("Spring Boot REST extension").
