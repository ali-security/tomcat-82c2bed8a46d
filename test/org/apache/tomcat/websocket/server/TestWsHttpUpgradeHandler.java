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
package org.apache.tomcat.websocket.server;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.annotation.PreDestroy;
import jakarta.websocket.ClientEndpointConfig;
import jakarta.websocket.ContainerProvider;
import jakarta.websocket.DeploymentException;
import jakarta.websocket.EncodeException;
import jakarta.websocket.Encoder;
import jakarta.websocket.Endpoint;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.WebSocketContainer;
import jakarta.websocket.server.ServerEndpoint;
import jakarta.websocket.server.ServerEndpointConfig;

import org.junit.Assert;
import org.junit.Test;

import org.apache.tomcat.websocket.TesterMessageCountClient.TesterProgrammaticEndpoint;
import org.apache.tomcat.websocket.WebSocketBaseTest;
import org.apache.tomcat.websocket.WsWebSocketContainer;

/**
 * Tests that the resources associated with a WebSocket session are released when the session can not be fully
 * established or is closed.
 */
public class TestWsHttpUpgradeHandler extends WebSocketBaseTest {

    /*
     * If the end point's onOpen method fails, the session is never registered with the container so it is never seen by
     * the session close timeout processing. The session has to be closed when the error is handled, so the encoders are
     * released.
     */
    @Test
    public void testEncodersReleasedWhenOnOpenFails() throws Exception {
        TesterTrackingEncoder.reset();

        startServer(OnOpenFailsConfig.class);

        WebSocketContainer wsContainer = ContainerProvider.getWebSocketContainer();
        try {
            try {
                wsContainer.connectToServer(TesterProgrammaticEndpoint.class,
                        ClientEndpointConfig.Builder.create().build(),
                        new URI("ws://localhost:" + getPort() + OnOpenFailsConfig.PATH));
            } catch (DeploymentException | IOException e) {
                // The server closes the connection as soon as the WebSocket connection is established. Depending on
                // timing, the client may not see an open connection. It is the clean-up on the server that is tested.
            }

            int count = 0;
            while (count < 100 && TesterTrackingEncoder.DESTROY_COUNT.get() == 0) {
                Thread.sleep(100);
                count++;
            }

            Assert.assertEquals(1, TesterTrackingEncoder.INIT_COUNT.get());
            Assert.assertEquals(1, TesterTrackingEncoder.DESTROY_COUNT.get());
        } finally {
            ((WsWebSocketContainer) wsContainer).destroy();
        }
    }


    /*
     * Annotated POJO end points are wrapped before use. The instance manager has to be asked to destroy the POJO it
     * created rather than the wrapper, else the clean-up the instance manager performs for that instance is skipped.
     */
    @Test
    public void testPojoEndpointInstanceDestroyedOnClose() throws Exception {
        PreDestroyPojo.PRE_DESTROY_COUNT.set(0);

        startServer(PreDestroyConfig.class);

        WebSocketContainer wsContainer = ContainerProvider.getWebSocketContainer();
        try {
            Session wsSession = wsContainer.connectToServer(TesterProgrammaticEndpoint.class,
                    ClientEndpointConfig.Builder.create().build(),
                    new URI("ws://localhost:" + getPort() + PreDestroyPojo.PATH));
            wsSession.close();

            int count = 0;
            while (count < 100 && PreDestroyPojo.PRE_DESTROY_COUNT.get() == 0) {
                Thread.sleep(100);
                count++;
            }

            Assert.assertEquals(1, PreDestroyPojo.PRE_DESTROY_COUNT.get());
        } finally {
            ((WsWebSocketContainer) wsContainer).destroy();
        }
    }


    public static class OnOpenFailsConfig extends TesterEndpointConfig {

        public static final String PATH = "/onOpenFails";

        @Override
        protected ServerEndpointConfig getServerEndpointConfig() {
            return ServerEndpointConfig.Builder.create(OnOpenFailsEndpoint.class, PATH)
                    .encoders(List.of(TesterTrackingEncoder.class)).build();
        }
    }


    public static class OnOpenFailsEndpoint extends Endpoint {

        @Override
        public void onOpen(Session session, EndpointConfig config) {
            throw new IllegalStateException("onOpen failed");
        }
    }


    public static class TesterTrackingEncoder implements Encoder.Text<String> {

        static final AtomicInteger INIT_COUNT = new AtomicInteger();
        static final AtomicInteger DESTROY_COUNT = new AtomicInteger();

        static void reset() {
            INIT_COUNT.set(0);
            DESTROY_COUNT.set(0);
        }

        @Override
        public void init(EndpointConfig endpointConfig) {
            INIT_COUNT.incrementAndGet();
        }

        @Override
        public void destroy() {
            DESTROY_COUNT.incrementAndGet();
        }

        @Override
        public String encode(String object) throws EncodeException {
            return object;
        }
    }


    public static class PreDestroyConfig extends TesterEndpointConfig {

        @Override
        protected Class<?> getEndpointClass() {
            return PreDestroyPojo.class;
        }
    }


    @ServerEndpoint(PreDestroyPojo.PATH)
    public static class PreDestroyPojo {

        public static final String PATH = "/preDestroy";

        static final AtomicInteger PRE_DESTROY_COUNT = new AtomicInteger();

        @OnOpen
        public void onOpen() {
            // NO-OP
        }

        @PreDestroy
        public void preDestroy() {
            PRE_DESTROY_COUNT.incrementAndGet();
        }
    }
}
