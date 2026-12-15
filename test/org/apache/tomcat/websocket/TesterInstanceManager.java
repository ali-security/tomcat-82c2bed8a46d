/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.tomcat.websocket;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import javax.naming.NamingException;

import org.apache.tomcat.InstanceManager;

/**
 * An {@link InstanceManager} that keeps track of the instances it has created or registered and that it has not yet
 * been asked to destroy. Instance managers such as the one used for CDI hold a reference to every instance they create
 * until that instance is destroyed so tests use this to check that every instance obtained from the instance manager
 * is released.
 */
public class TesterInstanceManager implements InstanceManager {

    private final Set<Object> liveInstances = Collections.newSetFromMap(new IdentityHashMap<>());
    private final AtomicInteger createdCount = new AtomicInteger();
    private volatile boolean failRegistration = false;


    @Override
    public Object newInstance(Class<?> clazz) throws IllegalAccessException, InvocationTargetException,
            NamingException, InstantiationException, IllegalArgumentException, NoSuchMethodException,
            SecurityException {
        Object instance = clazz.getConstructor().newInstance();
        track(instance);
        return instance;
    }


    @Override
    public Object newInstance(String className) throws IllegalAccessException, InvocationTargetException,
            NamingException, InstantiationException, ClassNotFoundException, IllegalArgumentException,
            NoSuchMethodException, SecurityException {
        return newInstance(Class.forName(className));
    }


    @Override
    public Object newInstance(String fqcn, ClassLoader classLoader) throws IllegalAccessException,
            InvocationTargetException, NamingException, InstantiationException, ClassNotFoundException,
            IllegalArgumentException, NoSuchMethodException, SecurityException {
        return newInstance(classLoader.loadClass(fqcn));
    }


    @Override
    public void newInstance(Object o) throws IllegalAccessException, InvocationTargetException, NamingException {
        if (failRegistration) {
            throw new NamingException("Failed to register [" + o.getClass().getName() + "]");
        }
        track(o);
    }


    @Override
    public void destroyInstance(Object o) throws IllegalAccessException, InvocationTargetException {
        synchronized (liveInstances) {
            liveInstances.remove(o);
        }
    }


    /**
     * Configures whether {@link #newInstance(Object)} fails, simulating an instance manager that is unable to register
     * an instance that was created by the application.
     *
     * @param failRegistration {@code true} if registration should fail
     */
    public void setFailRegistration(boolean failRegistration) {
        this.failRegistration = failRegistration;
    }


    /**
     * @return the number of instances this instance manager has created or registered
     */
    public int getCreatedCount() {
        return createdCount.get();
    }


    /**
     * @return the instances this instance manager has created or registered and has not been asked to destroy
     */
    public List<Object> getLiveInstances() {
        synchronized (liveInstances) {
            return new ArrayList<>(liveInstances);
        }
    }


    private void track(Object instance) {
        createdCount.incrementAndGet();
        synchronized (liveInstances) {
            liveInstances.add(instance);
        }
    }
}
