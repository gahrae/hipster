# Contributing to this fork of Hipster4j

Thank you for your interest in contributing! This repository, [gahrae/hipster](https://github.com/gahrae/hipster), is a
fork of [Hipster4j](https://github.com/citiususc/hipster) by CITIUS (University of Santiago de Compostela): see the
[README](README.md#about-this-fork) for how it differs. Issues and pull requests for the fork go here, not to the
original repository.

You can contribute by:

- Reporting bugs or asking for features.
- Fixing bugs or adding algorithms, examples, or problems to the designer.
- Improving the documentation, the algorithm guide or the problem designer.

## Issues

Open issues in [this repository](https://github.com/gahrae/hipster/issues). Please check first that the issue doesn't
exist yet. For a bug, include a small problem that shows it: a graph in the designer's text notation (the designer's
*Share link* or *Export* gives one) is ideal.

## Pull requests

1. For a new feature, open an issue first to discuss it.
2. Fork the repository and create a branch from `1.0.X`, the development branch:

   ```
   git clone git@github.com:<your-user>/hipster.git
   cd hipster
   git checkout -b my-feature origin/1.0.X
   ```

3. Make your changes, with tests. New algorithms need unit tests in `hipster-core`; it helps to compare their results
   with a simple, obviously correct search (brute force or Dijkstra) on random graphs, like `ADStarForwardTest` or
   `MultiobjectiveLSTest`.
4. Check that the build passes. The library needs JDK 11 or later:

   ```
   mvn install
   ```

   If you changed the designer (or algorithms it uses), also build it with JDK 17 or later and Node.js 22.18 or later.
   This runs its Java tests and checks the generated code on the JVM; then run the browser tests:

   ```
   mvn install -Pdesigner
   cd hipster-designer/web && npm run test:e2e
   ```

5. Keep each commit to one change, with a short message that says what it does. Keep your branch up to date with
   `git rebase origin/1.0.X`.
6. Push the branch to your fork and open a pull request against `1.0.X`.

## License

By contributing, you agree to license your contribution under the [Apache 2.0 license](LICENSE). Add the license header
used by the other source files to each new file you create.
