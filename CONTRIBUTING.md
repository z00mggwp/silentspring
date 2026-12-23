# Contributing

- `Kind.java` has the annotations and what turns them on
- `Classes.java` reads the classes
- `Check.java` has the rules

`mvn package`, then `bash tests/truth.sh` starts the real Spring programs and compares.

For a new rule, write a method in `tests/app` that measures whether the annotation worked. If the measured list and the one of silentspring are the same, it is done.

A wrong finding is the best report. Please add the class, or as much of it as you can show.
