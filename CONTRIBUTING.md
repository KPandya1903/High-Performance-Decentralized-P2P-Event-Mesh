# Contributing to High-Performance Decentralized P2P Event Mesh

First off, thank you for considering contributing to this project! This document provides guidelines and best practices for contributing.

## Table of Contents

- [Code of Conduct](#code-of-conduct)
- [Getting Started](#getting-started)
- [Development Setup](#development-setup)
- [How to Contribute](#how-to-contribute)
- [Coding Standards](#coding-standards)
- [Testing Guidelines](#testing-guidelines)
- [Commit Messages](#commit-messages)
- [Pull Request Process](#pull-request-process)

## Code of Conduct

This project adheres to a code of conduct that all contributors are expected to follow:

- Be respectful and inclusive
- Welcome newcomers and help them get started
- Focus on what is best for the community
- Show empathy towards other community members

## Getting Started

1. Fork the repository on GitHub
2. Clone your fork locally
3. Create a new branch for your feature or bugfix
4. Make your changes
5. Test your changes thoroughly
6. Submit a pull request

## Development Setup

### Prerequisites

- Java 17 or higher
- Maven 3.6+
- Git
- A Java IDE (IntelliJ IDEA, Eclipse, or VS Code recommended)

### Initial Setup

```bash
# Clone your fork
git clone https://github.com/YOUR_USERNAME/High-Performance-Decentralized-P2P-Event-Mesh.git
cd High-Performance-Decentralized-P2P-Event-Mesh

# Add upstream remote
git remote add upstream https://github.com/KPandya1903/High-Performance-Decentralized-P2P-Event-Mesh.git

# Build the project
mvn clean compile

# Run tests (when available)
mvn test

# Create executable JAR
mvn package
```

### Staying Up to Date

```bash
# Fetch upstream changes
git fetch upstream

# Merge upstream changes into your main branch
git checkout main
git merge upstream/main

# Push updates to your fork
git push origin main
```

## How to Contribute

### Reporting Bugs

Before creating a bug report:
- Check existing issues to avoid duplicates
- Collect relevant information (stack traces, logs, steps to reproduce)

When filing a bug report, include:
- Clear, descriptive title
- Detailed steps to reproduce
- Expected vs. actual behavior
- Environment details (Java version, OS, etc.)
- Logs or error messages

### Suggesting Enhancements

Enhancement suggestions are welcome! Include:
- Clear use case and motivation
- Detailed description of proposed functionality
- Examples of how it would work
- Any potential drawbacks or considerations

### Contributing Code

Areas where contributions are especially welcome:
- Bug fixes
- Performance improvements
- Documentation improvements
- Test coverage
- New features from the roadmap (see README.md)

## Coding Standards

### Java Style Guidelines

Follow standard Java conventions:

```java
// Class names: PascalCase
public class ChordNode { }

// Method names: camelCase
public void findSuccessor() { }

// Constants: UPPER_SNAKE_CASE
private static final int FINGER_TABLE_SIZE = 160;

// Variables: camelCase
private String nodeId;

// Indentation: 4 spaces (no tabs)
if (condition) {
    doSomething();
}
```

### Code Quality

- Write clear, self-documenting code
- Add comments only when logic is not obvious
- Keep methods focused and under 50 lines when possible
- Follow SOLID principles
- Avoid premature optimization

### Thread Safety

This project deals with concurrent operations:
- Use appropriate synchronization mechanisms
- Document thread-safety guarantees
- Prefer immutable objects when possible
- Use `ConcurrentHashMap` for shared mutable state

### Example Code Structure

```java
/**
 * Brief description of what this class does.
 *
 * Thread-safety: This class is thread-safe / not thread-safe
 */
public class ExampleClass {
    private final String immutableField;
    private final Lock lock = new ReentrantLock();

    public ExampleClass(String field) {
        this.immutableField = field;
    }

    /**
     * Brief description of method behavior.
     *
     * @param param description
     * @return description
     * @throws ExceptionType when this happens
     */
    public String exampleMethod(String param) {
        lock.lock();
        try {
            // Implementation
            return result;
        } finally {
            lock.unlock();
        }
    }
}
```

## Testing Guidelines

### Writing Tests

- Write unit tests for new functionality
- Maintain or improve code coverage
- Test edge cases and error conditions
- Use descriptive test names

### Test Structure

```java
@Test
public void findSuccessor_withValidKey_returnsCorrectNode() {
    // Arrange
    ChordNode node = new ChordNode("localhost:5001");
    String keyId = HashUtil.hash("test-key");

    // Act
    NodeInfo result = node.findSuccessor(keyId);

    // Assert
    assertNotNull(result);
    assertEquals(expectedNodeId, result.getNodeId());
}
```

### Running Tests

```bash
# Run all tests
mvn test

# Run specific test class
mvn test -Dtest=ChordNodeTest

# Run with coverage
mvn test jacoco:report
```

## Commit Messages

Write clear, meaningful commit messages following this format:

```
<type>: <subject>

<body>

<footer>
```

### Types

- `feat`: New feature
- `fix`: Bug fix
- `docs`: Documentation changes
- `style`: Code style changes (formatting, no logic changes)
- `refactor`: Code refactoring
- `perf`: Performance improvements
- `test`: Adding or updating tests
- `chore`: Build process or auxiliary tool changes

### Examples

```
feat: Add data replication to successor nodes

Implement replication factor of 3 to improve fault tolerance.
Keys are now replicated to the next 2 successors in the ring.

Closes #42
```

```
fix: Resolve race condition in finger table updates

Added proper synchronization to prevent concurrent modification
exceptions during stabilization.

Fixes #38
```

## Pull Request Process

### Before Submitting

1. Update documentation for any changed functionality
2. Add or update tests as needed
3. Ensure all tests pass: `mvn test`
4. Verify the build succeeds: `mvn clean package`
5. Update README.md if needed
6. Rebase on latest main branch

### Pull Request Template

```markdown
## Description
Brief description of changes

## Type of Change
- [ ] Bug fix
- [ ] New feature
- [ ] Breaking change
- [ ] Documentation update

## Testing
Describe testing performed

## Checklist
- [ ] Code follows project style guidelines
- [ ] Self-review completed
- [ ] Comments added for complex logic
- [ ] Documentation updated
- [ ] Tests added/updated
- [ ] All tests pass
- [ ] No new warnings introduced
```

### Review Process

1. Submit your PR with a clear description
2. Address review comments promptly
3. Update your branch as requested
4. Once approved, a maintainer will merge

### After Your PR is Merged

- Delete your feature branch
- Update your local main branch
- Celebrate your contribution!

## Development Workflow

### Feature Development

```bash
# Start from main branch
git checkout main
git pull upstream main

# Create feature branch
git checkout -b feature/my-new-feature

# Make changes and commit
git add .
git commit -m "feat: Add my new feature"

# Push to your fork
git push origin feature/my-new-feature

# Create pull request on GitHub
```

### Bug Fix

```bash
# Create bugfix branch
git checkout -b fix/issue-123

# Fix the bug and add test
git add .
git commit -m "fix: Resolve issue with stabilization"

# Push and create PR
git push origin fix/issue-123
```

## Additional Resources

- [Java Code Conventions](https://www.oracle.com/java/technologies/javase/codeconventions-contents.html)
- [gRPC Java Documentation](https://grpc.io/docs/languages/java/)
- [Chord Protocol Paper](https://pdos.csail.mit.edu/papers/chord:sigcomm01/chord_sigcomm.pdf)
- [Project Architecture](docs/ARCHITECTURE.md)

## Questions?

If you have questions:
- Check existing documentation
- Search closed issues
- Open a new issue with the `question` label

## Recognition

Contributors will be recognized in:
- Git commit history
- Release notes
- Contributors section (if added)

Thank you for contributing to making this project better!
