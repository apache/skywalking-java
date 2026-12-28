Changes by Version
==================
Release Notes.

9.9.0
------------------

* Trace the embedding call of the `spring-ai-1.x` plugin as its own span,
  `Spring-ai/<provider>/embeddings`, carrying `gen_ai.operation.name` (`embeddings`), `gen_ai.provider.name`,
  `gen_ai.request.model`, `gen_ai.response.model` and `gen_ai.usage.input_tokens`. The plugin traced the chat call,
  the stream, the vector store retrieval and the tool call, while an `EmbeddingModel` call produced no span: the
  interceptor on it only read the model name for the retrieval span, so the tokens and the time spent embedding were
  attributed to the retrieval. The span is a local one, because the retrieval span it runs under is an exit span and
  the agent folds an exit span created inside another exit span into the parent. `handleMethodException` now records
  the error type, which it left empty.

* Fix the `spring-ai-1.x` plugin recording the literal string `null` as the value of `gen_ai.request.top_k`,
  `gen_ai.request.temperature`, `gen_ai.request.top_p` and `gen_ai.request.model` on the span of a streaming chat
  request. `ChatOptions` returns `null` for a sampling setting the request does not carry, and `String.valueOf` turned
  that into a value the collector keeps as a real tag. The span of the non-streaming request already skipped them, so
  the two spans of one request carried different tags.

* Record `gen_ai.request.max_tokens`, `gen_ai.request.frequency_penalty` and `gen_ai.request.presence_penalty` on the
  spans of the `spring-ai-1.x` plugin. The `ChatOptions` of a request carries all three, and the OpenTelemetry GenAI
  semantic conventions list them as recommended span attributes, but the plugin recorded only the model name and the
  sampling settings. `gen_ai.request.stop_sequences` is left out because the conventions type it as a string array while
  a span tag holds one string, so the format of the join needs a decision first.

* Fix the gRPC server plugin leaking the trace context on an executor thread when `close` runs after
  `onCancel`. Both paths async-finish the same entry span, and the second `asyncFinish` threw before
  `stopSpan` (apache/skywalking#14268).
* Fix the `NullPointerException` thrown by the `postgresql-8.x` plugin when executing statements prepared with
  `Statement.RETURN_GENERATED_KEYS` or column names (apache/skywalking#14138).
* Fix the `NullPointerException` thrown by the Lettuce plugin and the lost trace context of reactive commands when
  Lettuce tracing is enabled, and when a reactive command is cancelled before it is written (apache/skywalking#14178).
* Trace the commands that Lettuce writes as a batch, such as `StatefulConnection#dispatch(Collection)`, with one
  `Lettuce/BATCH_WRITE` span. Stop the Lettuce plugin from starting a trace of its own for every reactive command
  created without an active trace, and from creating a span that is never finished for a command that is already
  cancelled or timed out when it is written.
* Share the `Lettuce/BATCH_WRITE` span among all commands of a batch: it ends when the last of them completes, and is an
  error when any of them fails. A batch of a cluster connection gets one span per slot, as Lettuce writes the commands
  of each slot as a batch of their own. Mark the span of a reactive Lettuce command as an error when Redis replies with
  an error, such as `WRONGTYPE`.
* Fix the `NullPointerException`s thrown by the `rocketMQ-5.x` plugin, and the callback span stopped by the wrong
  callback, when an asynchronous send with a callback succeeds on rocketmq-client 5.1.4 or later, which wraps the
  callback in a `SendCallback` of its own (apache/skywalking#14189).
* Fix the missing `peer` and `mq.broker` of the consumer spans of the `rocketMQ-client-java-5.x` plugin for push
  consumers built by rocketmq-client-java 5.0.8 or later, which construct `PushConsumerImpl` with another constructor.
* Stop the `rocketMQ-client-java-5.x` plugin from dropping the lite topic (rocketmq-client-java 5.1.0 or later) and the
  priority (5.2.0 or later) of the messages it traces, which turned them into normal messages. The plugin rebuilt every
  message to add its headers, and now adds them to the copy of the message that the client sends.
* Test the `rocketMQ-5.x` plugin with rocketmq-client 5.5, and the `rocketMQ-client-java-5.x` plugin with
  rocketmq-client-java 5.0, 5.1 and 5.2.
* Bump the netty shaded into the agent from `4.1.124.Final` to `4.1.139.Final` (with netty-tcnative-boringssl-static
  `2.0.70.Final` → `2.0.84.Final`, the version netty `4.1.139.Final` is built with) to clear the netty-codec,
  netty-codec-http, netty-codec-http2, netty-handler and netty-handler-proxy CVEs.
* Pack the source and binary release archives with GNU tar on Linux. The 9.8.0 archives were packed on macOS and
  carry macOS extended attributes, which made GNU tar print
  `Ignoring unknown extended header keyword 'LIBARCHIVE.xattr.com.apple.provenance'` for every entry
  (apache/skywalking#14271).
* Report the time to first token of a streaming call of the `spring-ai-1.x` plugin in the
  `gen_ai.response.time_to_first_chunk` tag, in seconds, the span attribute the OpenTelemetry GenAI semantic conventions
  define for it, instead of in `gen_ai.server.time_to_first_token`, in milliseconds, a name the conventions give to a
  metric. `Tags.GEN_AI_SERVER_TIME_TO_FIRST_TOKEN` is renamed to `Tags.GEN_AI_RESPONSE_TIME_TO_FIRST_CHUNK`. An OAP that
  reads only the previous tag shows no time to first token for the calls this agent traces.
* Fix the `spring-ai-1.x` plugin failing on a `ChatModel` implementation it does not list, such as an application's own
  `ChatModel` or a wrapper around a provider's. `ChatModelMetadataResolver` returned `null` for such a class instead of
  the `unknown` provider, so `call` and `stream` threw a `NullPointerException` before creating their exit span, and the
  `afterMethod` of `call` then stopped the span that was active before the call, such as the entry span of the request.
* Stop the `spring-ai-1.x` plugin from intercepting the `ChatModel#call(String)` and `ChatModel#call(Message...)` default
  methods, which cast their argument to `Prompt` and logged a `ClassCastException` as a plugin error on every call. Only
  `call(Prompt)`, which both of them delegate to, is intercepted now, as `stream` already is, and the span is unchanged.
* Bump test-only dependencies to clear security alerts: spring-context in the `motan-plugin` unit tests from
  `4.2.4.RELEASE` to `5.2.21.RELEASE`, and guava in the thrift plugin test scenario from `29.0-jre` to `33.7.2-jre`.
* Bump undertow in the `spring-ldap-3.x-4.x-scenario` test scenario from `2.3.25.Final` to `2.3.27.Final` to clear
  security alerts.
* Fix the agent stopping the application from starting when the default locale of the JVM is Turkish or Azerbaijani. The
  agent lower-cased the names of its settings in the default locale, where `I` becomes a dotless `ı`, so it looked for
  `agent.servıce_name`, found no service name, and the JVM aborted. In these locales, also fix the exception for an
  Oracle TNS URL with a lower-case `service_name`, the missing `cache.op` of Redis commands such as `INCR`, and the
  names of gRPC methods that start with `I`.

All issues and pull requests are [here](https://github.com/apache/skywalking/milestone/267?closed=1)

------------------
Find change logs of all versions [here](changes).
