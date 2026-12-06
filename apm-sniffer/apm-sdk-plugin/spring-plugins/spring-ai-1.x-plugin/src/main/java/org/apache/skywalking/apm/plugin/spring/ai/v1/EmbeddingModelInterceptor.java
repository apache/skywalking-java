/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package org.apache.skywalking.apm.plugin.spring.ai.v1;

import org.apache.skywalking.apm.agent.core.context.ContextManager;
import org.apache.skywalking.apm.agent.core.context.tag.Tags;
import org.apache.skywalking.apm.agent.core.context.trace.AbstractSpan;
import org.apache.skywalking.apm.agent.core.context.trace.SpanLayer;
import org.apache.skywalking.apm.agent.core.plugin.interceptor.enhance.EnhancedInstance;
import org.apache.skywalking.apm.agent.core.plugin.interceptor.enhance.InstanceMethodsAroundInterceptor;
import org.apache.skywalking.apm.agent.core.plugin.interceptor.enhance.MethodInterceptResult;
import org.apache.skywalking.apm.plugin.spring.ai.v1.common.ChatModelMetadataResolver;
import org.apache.skywalking.apm.plugin.spring.ai.v1.common.EmbeddingModelEnhanceContext;
import org.apache.skywalking.apm.plugin.spring.ai.v1.common.ErrorTypeResolver;
import org.apache.skywalking.apm.plugin.spring.ai.v1.contant.Constants;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.EmbeddingResponseMetadata;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;

public class EmbeddingModelInterceptor implements InstanceMethodsAroundInterceptor {

    @Override
    public void beforeMethod(EnhancedInstance objInst, Method method, Object[] allArguments, Class<?>[] argumentsTypes,
                             MethodInterceptResult result) {
        if (!ContextManager.isActive()) {
            return;
        }

        ChatModelMetadataResolver.ApiMetadata apiMetadata = ChatModelMetadataResolver.getMetadata(objInst);
        AbstractSpan span = ContextManager.createLocalSpan(
                "Spring-ai/" + apiMetadata.getProviderName() + "/embeddings");
        SpanLayer.asGenAI(span);
        span.setComponent(apiMetadata.getComponent());
        Tags.GEN_AI_OPERATION_NAME.set(span, Constants.EMBEDDINGS);
        Tags.GEN_AI_PROVIDER_NAME.set(span, apiMetadata.getProviderName());
    }

    @Override
    public Object afterMethod(EnhancedInstance objInst, Method method, Object[] allArguments, Class<?>[] argumentsTypes,
                              Object ret) {
        try {
            if (ret instanceof EmbeddingResponse) {
                EmbeddingResponseMetadata metadata = ((EmbeddingResponse) ret).getMetadata();
                if (metadata != null) {
                    collectResponseTags(allArguments, metadata);
                    collectEmbeddingModelName(objInst, metadata);
                }
            }
        } finally {
            if (ContextManager.isActive()) {
                ContextManager.stopSpan();
            }
        }
        return ret;
    }

    @Override
    public void handleMethodException(EnhancedInstance objInst, Method method, Object[] allArguments,
                                      Class<?>[] argumentsTypes, Throwable t) {
        if (ContextManager.isActive()) {
            AbstractSpan span = ContextManager.activeSpan();
            span.log(t);
            ErrorTypeResolver.setErrorType(span, t);
        }
    }

    private void collectResponseTags(Object[] allArguments, EmbeddingResponseMetadata metadata) {
        if (!ContextManager.isActive()) {
            return;
        }

        AbstractSpan span = ContextManager.activeSpan();
        String requestModel = requestModel(allArguments);
        if (!StringUtils.hasText(requestModel)) {
            requestModel = metadata.getModel();
        }
        if (StringUtils.hasText(requestModel)) {
            Tags.GEN_AI_REQUEST_MODEL.set(span, requestModel);
        }
        if (StringUtils.hasText(metadata.getModel())) {
            Tags.GEN_AI_RESPONSE_MODEL.set(span, metadata.getModel());
        }

        Usage usage = metadata.getUsage();
        if (usage != null && usage.getPromptTokens() != null) {
            Tags.GEN_AI_USAGE_INPUT_TOKENS.set(span, String.valueOf(usage.getPromptTokens()));
        }
    }

    private String requestModel(Object[] allArguments) {
        if (allArguments.length == 0 || !(allArguments[0] instanceof EmbeddingRequest)) {
            return null;
        }
        EmbeddingOptions options = ((EmbeddingRequest) allArguments[0]).getOptions();
        return options == null ? null : options.getModel();
    }

    private void collectEmbeddingModelName(EnhancedInstance objInst, EmbeddingResponseMetadata metadata) {
        String model = metadata.getModel();
        if (!StringUtils.hasText(model)) {
            return;
        }
        EmbeddingModelEnhanceContext context = getOrCreateContext(objInst);
        context.setEmbeddingModelNameIfAbsent(model);
    }

    private EmbeddingModelEnhanceContext getOrCreateContext(EnhancedInstance objInst) {
        Object context = objInst.getSkyWalkingDynamicField();
        if (context instanceof EmbeddingModelEnhanceContext) {
            return (EmbeddingModelEnhanceContext) context;
        }
        EmbeddingModelEnhanceContext embeddingModelEnhanceContext = new EmbeddingModelEnhanceContext();
        objInst.setSkyWalkingDynamicField(embeddingModelEnhanceContext);
        return embeddingModelEnhanceContext;
    }
}
