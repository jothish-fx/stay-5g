# Contributing

The most useful thing you can send is a phone report: which model and version you have, and which route worked. Use the "Report your phone" form.

For code, open an issue first if the change is large. Every change to switching needs a test in `network`. Run this before you send it:

    ./gradlew testDebugUnitTest verifyRoborazziDebug lintDebug

Never include phone numbers, SIM numbers or cell IDs in a report or a log.
