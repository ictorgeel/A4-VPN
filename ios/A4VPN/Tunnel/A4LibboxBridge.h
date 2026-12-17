#import <Foundation/Foundation.h>
#import <NetworkExtension/NetworkExtension.h>
#import <Libbox/Libbox.h>

NS_ASSUME_NONNULL_BEGIN

/// Objective-C boundary for the GoMobile-generated v1.14.7 APIs. Keeping this
/// boundary in Objective-C avoids Swift importer collisions between Go classes
/// and same-named protocols in Libbox.objc.h.
@interface A4LibboxBridge : NSObject
- (nullable NSString *)startWithProvider:(NEPacketTunnelProvider *)provider config:(NSString *)config NS_SWIFT_NAME(start(provider:config:));
- (void)stop;
@end

NS_ASSUME_NONNULL_END
