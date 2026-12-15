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

import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.List;

import jakarta.websocket.ClientEndpointConfig;
import jakarta.websocket.DeploymentException;
import jakarta.websocket.EncodeException;
import jakarta.websocket.Encoder;
import jakarta.websocket.Endpoint;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.Session;
import jakarta.websocket.server.ServerEndpointConfig;

import org.junit.Assert;
import org.junit.Test;

import org.apache.tomcat.InstanceManager;

public class TestWsSession {

    /*
     * The encoders are created before the end point instance. If the session can not be created, the encoders created
     * so far have to be released since nothing else will release them.
     */
    @Test
    public void testEncodersReleasedWhenEncoderInitFails() throws Exception {
        TesterInstanceManager instanceManager = new TesterInstanceManager();
        ClientEndpointConfig config = ClientEndpointConfig.Builder.create()
                .encoders(List.of(TesterEncoder.class, TesterEncoderInitFails.class)).build();

        try {
            createClientSession(instanceManager, new EndpointClassHolder(TesterLocalEndpoint.class), config);
            Assert.fail("The session should not have been created");
        } catch (IllegalStateException expected) {
            // Expected
        }

        // Both encoders were created and both have to be released
        assertAllReleased(instanceManager, 2);
    }


    @Test
    public void testEncodersReleasedWhenEncoderCreationFails() throws Exception {
        TesterInstanceManager instanceManager = new TesterInstanceManager();
        ClientEndpointConfig config = ClientEndpointConfig.Builder.create()
                .encoders(List.of(TesterEncoder.class, TesterEncoderNoDefaultConstructor.class)).build();

        try {
            createClientSession(instanceManager, new EndpointClassHolder(TesterLocalEndpoint.class), config);
            Assert.fail("The session should not have been created");
        } catch (DeploymentException expected) {
            // Expected
        }

        // The first encoder was created and has to be released
        assertAllReleased(instanceManager, 1);
    }


    @Test
    public void testEncodersReleasedWhenClientEndpointCreationFails() throws Exception {
        TesterInstanceManager instanceManager = new TesterInstanceManager();
        ClientEndpointConfig config =
                ClientEndpointConfig.Builder.create().encoders(List.of(TesterEncoder.class)).build();
        ClientEndpointHolder holder = new ClientEndpointHolder() {

            @Override
            public String getClassName() {
                return TesterLocalEndpoint.class.getName();
            }

            @Override
            public Endpoint getInstance(InstanceManager im) {
                throw new IllegalStateException("Failed to create end point");
            }
        };

        try {
            createClientSession(instanceManager, holder, config);
            Assert.fail("The session should not have been created");
        } catch (IllegalStateException expected) {
            // Expected
        }

        assertAllReleased(instanceManager, 1);
    }


    @Test
    public void testEncodersReleasedWhenClientEndpointConstructorFails() throws Exception {
        TesterInstanceManager instanceManager = new TesterInstanceManager();
        ClientEndpointConfig config =
                ClientEndpointConfig.Builder.create().encoders(List.of(TesterEncoder.class)).build();

        try {
            createClientSession(instanceManager, new EndpointClassHolder(TesterLocalEndpointConstructorFails.class),
                    config);
            Assert.fail("The session should not have been created");
        } catch (DeploymentException expected) {
            // Expected
        }

        assertAllReleased(instanceManager, 1);
    }


    @Test
    public void testEncodersReleasedWhenServerEndpointCreationFails() throws Exception {
        TesterInstanceManager instanceManager = new TesterInstanceManager();
        ServerEndpointConfig config = createServerEndpointConfig(
                new TesterConfigurator(new InstantiationException("Failed to create end point")));

        try {
            createServerSession(instanceManager, config);
            Assert.fail("The session should not have been created");
        } catch (DeploymentException expected) {
            // Expected
        }

        assertAllReleased(instanceManager, 1);
    }


    @Test
    public void testEncodersReleasedWhenServerEndpointCreationFailsUnchecked() throws Exception {
        TesterInstanceManager instanceManager = new TesterInstanceManager();
        ServerEndpointConfig config = createServerEndpointConfig(
                new TesterConfigurator(new IllegalStateException("Failed to create end point")));

        try {
            createServerSession(instanceManager, config);
            Assert.fail("The session should not have been created");
        } catch (IllegalStateException expected) {
            // Expected
        }

        assertAllReleased(instanceManager, 1);
    }


    @Test
    public void testEncodersReleasedWhenServerEndpointRegistrationFails() throws Exception {
        TesterInstanceManager instanceManager = new TesterInstanceManager();
        // The end point instance is created by the configurator but the instance manager fails to register it
        instanceManager.setFailRegistration(true);
        ServerEndpointConfig config = createServerEndpointConfig(new TesterConfigurator(null));

        try {
            createServerSession(instanceManager, config);
            Assert.fail("The session should not have been created");
        } catch (DeploymentException expected) {
            // Expected
        }

        assertAllReleased(instanceManager, 1);
    }


    private static void assertAllReleased(TesterInstanceManager instanceManager, int expectedCreated) {
        Assert.assertEquals(expectedCreated, instanceManager.getCreatedCount());
        List<Object> liveInstances = instanceManager.getLiveInstances();
        Assert.assertTrue("Instances not released: " + liveInstances, liveInstances.isEmpty());
    }


    private static WsWebSocketContainer createContainer(InstanceManager instanceManager) {
        WsWebSocketContainer container = new WsWebSocketContainer();
        container.setInstanceManager(instanceManager);
        return container;
    }


    private static void createClientSession(InstanceManager instanceManager, ClientEndpointHolder holder,
            ClientEndpointConfig config) throws DeploymentException {
        new WsSession(holder, new WsRemoteEndpointImplClient(null), createContainer(instanceManager),
                Collections.emptyList(), null, Collections.emptyMap(), false, config);
    }


    private static ServerEndpointConfig createServerEndpointConfig(ServerEndpointConfig.Configurator configurator) {
        return ServerEndpointConfig.Builder.create(TesterLocalEndpoint.class, "/")
                .encoders(List.of(TesterEncoder.class)).configurator(configurator).build();
    }


    private static void createServerSession(InstanceManager instanceManager, ServerEndpointConfig config)
            throws DeploymentException {
        new WsSession(new WsRemoteEndpointImplClient(null), createContainer(instanceManager), null, null, null, null,
                null, Collections.emptyList(), null, Collections.emptyMap(), false, config);
    }


    public static class TesterLocalEndpoint extends Endpoint {

        @Override
        public void onOpen(Session session, EndpointConfig config) {
            // NO-OP
        }
    }


    public static class TesterLocalEndpointConstructorFails extends Endpoint {

        public TesterLocalEndpointConstructorFails() {
            throw new IllegalStateException("Failed to construct end point");
        }

        @Override
        public void onOpen(Session session, EndpointConfig config) {
            // NO-OP
        }
    }


    public static class TesterEncoder implements Encoder.Text<String> {

        @Override
        public String encode(String object) throws EncodeException {
            return object;
        }
    }


    public static class TesterEncoderInitFails implements Encoder.Text<Long> {

        @Override
        public void init(EndpointConfig endpointConfig) {
            throw new IllegalStateException("Failed to initialise encoder");
        }

        @Override
        public String encode(Long object) throws EncodeException {
            return object.toString();
        }
    }


    public static class TesterEncoderNoDefaultConstructor implements Encoder.Text<Integer> {

        public TesterEncoderNoDefaultConstructor(@SuppressWarnings("unused") String unused) {
            // NO-OP
        }

        @Override
        public String encode(Integer object) throws EncodeException {
            return object.toString();
        }
    }


    private static class TesterConfigurator extends ServerEndpointConfig.Configurator {

        private final Exception failure;

        TesterConfigurator(Exception failure) {
            this.failure = failure;
        }

        @Override
        public <T> T getEndpointInstance(Class<T> clazz) throws InstantiationException {
            if (failure instanceof InstantiationException) {
                throw (InstantiationException) failure;
            } else if (failure instanceof RuntimeException) {
                throw (RuntimeException) failure;
            }
            try {
                return clazz.getConstructor().newInstance();
            } catch (ReflectiveOperationException e) {
                InstantiationException ie = new InstantiationException(e.getMessage());
                ie.initCause(e);
                throw ie;
            }
        }
    }


    @Test
    public void testAppendCloseReasonWithTruncation01() {
        doTestAppendCloseReasonWithTruncation(100);
    }


    @Test
    public void testAppendCloseReasonWithTruncation02() {
        doTestAppendCloseReasonWithTruncation(119);
    }


    @Test
    public void testAppendCloseReasonWithTruncation03() {
        doTestAppendCloseReasonWithTruncation(120);
    }


    @Test
    public void testAppendCloseReasonWithTruncation04() {
        doTestAppendCloseReasonWithTruncation(121);
    }


    @Test
    public void testAppendCloseReasonWithTruncation05() {
        doTestAppendCloseReasonWithTruncation(122);
    }


    @Test
    public void testAppendCloseReasonWithTruncation06() {
        doTestAppendCloseReasonWithTruncation(123);
    }


    @Test
    public void testAppendCloseReasonWithTruncation07() {
        doTestAppendCloseReasonWithTruncation(124);
    }


    @Test
    public void testAppendCloseReasonWithTruncation08() {
        doTestAppendCloseReasonWithTruncation(125);
    }


    @Test
    public void testAppendCloseReasonWithTruncation09() {
        doTestAppendCloseReasonWithTruncation(150);
    }


    private void doTestAppendCloseReasonWithTruncation(int reasonLength) {
        StringBuilder reason = new StringBuilder(reasonLength);
        for (int i = 0; i < reasonLength; i++) {
            reason.append('a');
        }

        ByteBuffer buf = ByteBuffer.allocate(256);

        WsSession.appendCloseReasonWithTruncation(buf, reason.toString());

        // Check the position and contents
        if (reasonLength <= 123) {
            Assert.assertEquals(reasonLength, buf.position());
            for (int i = 0; i < reasonLength; i++) {
                Assert.assertEquals('a', buf.get(i));
            }
        } else {
            // Must have been truncated
            Assert.assertEquals(123, buf.position());
            for (int i = 0; i < 120; i++) {
                Assert.assertEquals('a', buf.get(i));
            }
            Assert.assertEquals(0xE2, buf.get(120) & 0xFF);
            Assert.assertEquals(0x80, buf.get(121) & 0xFF);
            Assert.assertEquals(0xA6, buf.get(122) & 0xFF);
        }
    }
}
