package bilibili.community.service.dm.v1;

import static io.grpc.MethodDescriptor.generateFullMethodName;

/**
 */
@javax.annotation.Generated(
    value = "by gRPC proto compiler (version 1.72.0)",
    comments = "Source: bilibili/community/service/dm/v1/dm.proto")
@io.grpc.stub.annotations.GrpcGenerated
public final class DMGrpc {

  private DMGrpc() {}

  public static final java.lang.String SERVICE_NAME = "bilibili.community.service.dm.v1.DM";

  // Static method descriptors that strictly reflect the proto.
  private static volatile io.grpc.MethodDescriptor<bilibili.community.service.dm.v1.DmViewReq,
      bilibili.community.service.dm.v1.DmViewReply> getDmViewMethod;

  @io.grpc.stub.annotations.RpcMethod(
      fullMethodName = SERVICE_NAME + '/' + "DmView",
      requestType = bilibili.community.service.dm.v1.DmViewReq.class,
      responseType = bilibili.community.service.dm.v1.DmViewReply.class,
      methodType = io.grpc.MethodDescriptor.MethodType.UNARY)
  public static io.grpc.MethodDescriptor<bilibili.community.service.dm.v1.DmViewReq,
      bilibili.community.service.dm.v1.DmViewReply> getDmViewMethod() {
    io.grpc.MethodDescriptor<bilibili.community.service.dm.v1.DmViewReq, bilibili.community.service.dm.v1.DmViewReply> getDmViewMethod;
    if ((getDmViewMethod = DMGrpc.getDmViewMethod) == null) {
      synchronized (DMGrpc.class) {
        if ((getDmViewMethod = DMGrpc.getDmViewMethod) == null) {
          DMGrpc.getDmViewMethod = getDmViewMethod =
              io.grpc.MethodDescriptor.<bilibili.community.service.dm.v1.DmViewReq, bilibili.community.service.dm.v1.DmViewReply>newBuilder()
              .setType(io.grpc.MethodDescriptor.MethodType.UNARY)
              .setFullMethodName(generateFullMethodName(SERVICE_NAME, "DmView"))
              .setSampledToLocalTracing(true)
              .setRequestMarshaller(io.grpc.protobuf.lite.ProtoLiteUtils.marshaller(
                  bilibili.community.service.dm.v1.DmViewReq.getDefaultInstance()))
              .setResponseMarshaller(io.grpc.protobuf.lite.ProtoLiteUtils.marshaller(
                  bilibili.community.service.dm.v1.DmViewReply.getDefaultInstance()))
              .build();
        }
      }
    }
    return getDmViewMethod;
  }

  /**
   * Creates a new async stub that supports all call types for the service
   */
  public static DMStub newStub(io.grpc.Channel channel) {
    io.grpc.stub.AbstractStub.StubFactory<DMStub> factory =
      new io.grpc.stub.AbstractStub.StubFactory<DMStub>() {
        @java.lang.Override
        public DMStub newStub(io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
          return new DMStub(channel, callOptions);
        }
      };
    return DMStub.newStub(factory, channel);
  }

  /**
   * Creates a new blocking-style stub that supports all types of calls on the service
   */
  public static DMBlockingV2Stub newBlockingV2Stub(
      io.grpc.Channel channel) {
    io.grpc.stub.AbstractStub.StubFactory<DMBlockingV2Stub> factory =
      new io.grpc.stub.AbstractStub.StubFactory<DMBlockingV2Stub>() {
        @java.lang.Override
        public DMBlockingV2Stub newStub(io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
          return new DMBlockingV2Stub(channel, callOptions);
        }
      };
    return DMBlockingV2Stub.newStub(factory, channel);
  }

  /**
   * Creates a new blocking-style stub that supports unary and streaming output calls on the service
   */
  public static DMBlockingStub newBlockingStub(
      io.grpc.Channel channel) {
    io.grpc.stub.AbstractStub.StubFactory<DMBlockingStub> factory =
      new io.grpc.stub.AbstractStub.StubFactory<DMBlockingStub>() {
        @java.lang.Override
        public DMBlockingStub newStub(io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
          return new DMBlockingStub(channel, callOptions);
        }
      };
    return DMBlockingStub.newStub(factory, channel);
  }

  /**
   * Creates a new ListenableFuture-style stub that supports unary calls on the service
   */
  public static DMFutureStub newFutureStub(
      io.grpc.Channel channel) {
    io.grpc.stub.AbstractStub.StubFactory<DMFutureStub> factory =
      new io.grpc.stub.AbstractStub.StubFactory<DMFutureStub>() {
        @java.lang.Override
        public DMFutureStub newStub(io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
          return new DMFutureStub(channel, callOptions);
        }
      };
    return DMFutureStub.newStub(factory, channel);
  }

  /**
   */
  public interface AsyncService {

    /**
     */
    default void dmView(bilibili.community.service.dm.v1.DmViewReq request,
        io.grpc.stub.StreamObserver<bilibili.community.service.dm.v1.DmViewReply> responseObserver) {
      io.grpc.stub.ServerCalls.asyncUnimplementedUnaryCall(getDmViewMethod(), responseObserver);
    }
  }

  /**
   * Base class for the server implementation of the service DM.
   */
  public static abstract class DMImplBase
      implements io.grpc.BindableService, AsyncService {

    @java.lang.Override public final io.grpc.ServerServiceDefinition bindService() {
      return DMGrpc.bindService(this);
    }
  }

  /**
   * A stub to allow clients to do asynchronous rpc calls to service DM.
   */
  public static final class DMStub
      extends io.grpc.stub.AbstractAsyncStub<DMStub> {
    private DMStub(
        io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
      super(channel, callOptions);
    }

    @java.lang.Override
    protected DMStub build(
        io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
      return new DMStub(channel, callOptions);
    }

    /**
     */
    public void dmView(bilibili.community.service.dm.v1.DmViewReq request,
        io.grpc.stub.StreamObserver<bilibili.community.service.dm.v1.DmViewReply> responseObserver) {
      io.grpc.stub.ClientCalls.asyncUnaryCall(
          getChannel().newCall(getDmViewMethod(), getCallOptions()), request, responseObserver);
    }
  }

  /**
   * A stub to allow clients to do synchronous rpc calls to service DM.
   */
  public static final class DMBlockingV2Stub
      extends io.grpc.stub.AbstractBlockingStub<DMBlockingV2Stub> {
    private DMBlockingV2Stub(
        io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
      super(channel, callOptions);
    }

    @java.lang.Override
    protected DMBlockingV2Stub build(
        io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
      return new DMBlockingV2Stub(channel, callOptions);
    }

    /**
     */
    public bilibili.community.service.dm.v1.DmViewReply dmView(bilibili.community.service.dm.v1.DmViewReq request) {
      return io.grpc.stub.ClientCalls.blockingUnaryCall(
          getChannel(), getDmViewMethod(), getCallOptions(), request);
    }
  }

  /**
   * A stub to allow clients to do limited synchronous rpc calls to service DM.
   */
  public static final class DMBlockingStub
      extends io.grpc.stub.AbstractBlockingStub<DMBlockingStub> {
    private DMBlockingStub(
        io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
      super(channel, callOptions);
    }

    @java.lang.Override
    protected DMBlockingStub build(
        io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
      return new DMBlockingStub(channel, callOptions);
    }

    /**
     */
    public bilibili.community.service.dm.v1.DmViewReply dmView(bilibili.community.service.dm.v1.DmViewReq request) {
      return io.grpc.stub.ClientCalls.blockingUnaryCall(
          getChannel(), getDmViewMethod(), getCallOptions(), request);
    }
  }

  /**
   * A stub to allow clients to do ListenableFuture-style rpc calls to service DM.
   */
  public static final class DMFutureStub
      extends io.grpc.stub.AbstractFutureStub<DMFutureStub> {
    private DMFutureStub(
        io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
      super(channel, callOptions);
    }

    @java.lang.Override
    protected DMFutureStub build(
        io.grpc.Channel channel, io.grpc.CallOptions callOptions) {
      return new DMFutureStub(channel, callOptions);
    }

    /**
     */
    public com.google.common.util.concurrent.ListenableFuture<bilibili.community.service.dm.v1.DmViewReply> dmView(
        bilibili.community.service.dm.v1.DmViewReq request) {
      return io.grpc.stub.ClientCalls.futureUnaryCall(
          getChannel().newCall(getDmViewMethod(), getCallOptions()), request);
    }
  }

  private static final int METHODID_DM_VIEW = 0;

  private static final class MethodHandlers<Req, Resp> implements
      io.grpc.stub.ServerCalls.UnaryMethod<Req, Resp>,
      io.grpc.stub.ServerCalls.ServerStreamingMethod<Req, Resp>,
      io.grpc.stub.ServerCalls.ClientStreamingMethod<Req, Resp>,
      io.grpc.stub.ServerCalls.BidiStreamingMethod<Req, Resp> {
    private final AsyncService serviceImpl;
    private final int methodId;

    MethodHandlers(AsyncService serviceImpl, int methodId) {
      this.serviceImpl = serviceImpl;
      this.methodId = methodId;
    }

    @java.lang.Override
    @java.lang.SuppressWarnings("unchecked")
    public void invoke(Req request, io.grpc.stub.StreamObserver<Resp> responseObserver) {
      switch (methodId) {
        case METHODID_DM_VIEW:
          serviceImpl.dmView((bilibili.community.service.dm.v1.DmViewReq) request,
              (io.grpc.stub.StreamObserver<bilibili.community.service.dm.v1.DmViewReply>) responseObserver);
          break;
        default:
          throw new AssertionError();
      }
    }

    @java.lang.Override
    @java.lang.SuppressWarnings("unchecked")
    public io.grpc.stub.StreamObserver<Req> invoke(
        io.grpc.stub.StreamObserver<Resp> responseObserver) {
      switch (methodId) {
        default:
          throw new AssertionError();
      }
    }
  }

  public static final io.grpc.ServerServiceDefinition bindService(AsyncService service) {
    return io.grpc.ServerServiceDefinition.builder(getServiceDescriptor())
        .addMethod(
          getDmViewMethod(),
          io.grpc.stub.ServerCalls.asyncUnaryCall(
            new MethodHandlers<
              bilibili.community.service.dm.v1.DmViewReq,
              bilibili.community.service.dm.v1.DmViewReply>(
                service, METHODID_DM_VIEW)))
        .build();
  }

  private static volatile io.grpc.ServiceDescriptor serviceDescriptor;

  public static io.grpc.ServiceDescriptor getServiceDescriptor() {
    io.grpc.ServiceDescriptor result = serviceDescriptor;
    if (result == null) {
      synchronized (DMGrpc.class) {
        result = serviceDescriptor;
        if (result == null) {
          serviceDescriptor = result = io.grpc.ServiceDescriptor.newBuilder(SERVICE_NAME)
              .addMethod(getDmViewMethod())
              .build();
        }
      }
    }
    return result;
  }
}
