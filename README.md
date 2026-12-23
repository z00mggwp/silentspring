> **Note:** This project is no longer actively developed. The code and releases stay available.

# silentspring

`@Transactional`, `@Async`, `@Cacheable`, `@Retryable` and `@PreAuthorize` can do nothing at all in a Spring application, and nobody tells you. silentspring finds those places in your compiled classes.

```java
public void importAll(List<Order> orders) {
    orders.forEach(this::save);       // no transaction
}

@Transactional
public void save(Order order) { ... }
```

```text
$ java -jar silentspring.jar

shop/OrderService.java:14
  save() runs without its transaction
  Called on the same object, so @Transactional is skipped
  Move save() to another bean, or call it through one

1 place where an annotation does nothing, in 212 classes
```

Spring puts a proxy around your bean, and the proxy does the work of the annotation. A call that does not go through the proxy skips it. With `@PreAuthorize`, that means nobody checks who is calling.

## Use it

Get `silentspring.jar` from the [releases](https://github.com/z00mggwp/silentspring/releases). It needs Java 17 or newer.

```sh
java -jar silentspring.jar                 # in a project that is compiled, Maven or Gradle
java -jar silentspring.jar app.jar         # a finished program
```

It only reads the classes and does not start your program. It ends with 1 if it finds something, so it can stop a build:

```yaml
- run: |
    curl -sSfLO https://github.com/z00mggwp/silentspring/releases/latest/download/silentspring.jar
    java -jar silentspring.jar
```

## What it finds

- Methods called on the same object, also through a lambda or `this::method`
- Annotations on private, static and final methods
- `REQUIRES_NEW` that gets the transaction of its caller
- Annotations together with `@PostConstruct`, which runs before the proxy is there
- `@Async`, `@Cacheable`, `@Retryable` and `@PreAuthorize` without the `@Enable...` that turns them on

Your own annotations that carry one of these count as well.

It stays quiet where nothing is wrong: if the caller already runs in a transaction, if the method is called through an injected copy of the bean, if you use a `TransactionTemplate` in the same class, or if AspectJ does the work instead of proxies.

## Is it right?

The [tests](tests) start real Spring Boot programs, and every method measures whether its annotation worked: is there a transaction, is it another thread, was it run twice. The list of silent methods has to be the same as what silentspring says, without one more or less. This is checked with Spring Boot 3.2, 3.4 and 3.5.

Limits: it only looks inside one class, so a call to a method of the parent class is not seen. Annotations on interfaces are not seen either. With Spring 5 and older, annotations on methods that are not public do nothing as well, and it does not tell you that.

## License

MIT. The jar contains [ASM](https://asm.ow2.io), which has a BSD license.
