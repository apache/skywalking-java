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

package org.apache.skywalking.apm.agent.core.plugin.match;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.matcher.ElementMatcher;

import static net.bytebuddy.matcher.ElementMatchers.isInterface;
import static net.bytebuddy.matcher.ElementMatchers.not;

/**
 * Match the class, which directly implements an interface with the certain annotations. Only the interfaces declared
 * by the class itself are checked, and JDK proxies are not matched.
 */
public class InterfaceAnnotationMatch implements IndirectMatch {
    private final String[] annotations;

    private InterfaceAnnotationMatch(String[] annotations) {
        if (annotations == null || annotations.length == 0) {
            throw new IllegalArgumentException("annotations is null");
        }
        this.annotations = annotations;
    }

    @Override
    public ElementMatcher.Junction buildJunction() {
        return new ElementMatcher.Junction.AbstractBase<TypeDescription>() {
            @Override
            public boolean matches(TypeDescription target) {
                return isMatch(target);
            }

            @Override
            public String toString() {
                return "InterfaceAnnotationMatch(" + Arrays.toString(annotations) + ')';
            }
        }.and(not(isInterface()));
    }

    @Override
    public boolean isMatch(TypeDescription typeDescription) {
        // A Spring AOP proxy calls the controller it proxies, which is matched itself. A client proxy is not a
        // controller, nor is an annotation instance: every @RestController instance is a proxy implementing
        // RestController, which is annotated with @Controller.
        TypeDescription.Generic superClass = typeDescription.getSuperClass();
        if (superClass != null && superClass.asErasure().represents(Proxy.class)) {
            return false;
        }
        for (TypeDescription implInterface : typeDescription.getInterfaces().asErasures()) {
            List<String> annotationList = new ArrayList<String>(Arrays.asList(annotations));
            for (AnnotationDescription annotation : implInterface.getDeclaredAnnotations()) {
                annotationList.remove(annotation.getAnnotationType().getActualName());
            }
            if (annotationList.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public static IndirectMatch byInterfaceAnnotationMatch(String... annotations) {
        return new InterfaceAnnotationMatch(annotations);
    }
}
