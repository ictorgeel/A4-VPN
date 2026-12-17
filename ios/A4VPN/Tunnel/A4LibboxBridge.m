#import "A4LibboxBridge.h"
#import <Network/Network.h>

static NSString *const A4AppGroup = @"group.com.a4vpn.ios";

@interface A4EmptyNetworkInterfaceIterator : NSObject <LibboxNetworkInterfaceIterator>
@end
@implementation A4EmptyNetworkInterfaceIterator
- (BOOL)hasNext { return NO; }
- (LibboxNetworkInterface *)next { return nil; }
@end

@interface A4LibboxBridge () <LibboxPlatformInterface, LibboxCommandServerHandler, LibboxCommandClientHandler>
@property(nonatomic, weak) NEPacketTunnelProvider *provider;
@property(nonatomic, strong) LibboxCommandServer *server;
@property(nonatomic, strong) LibboxCommandClient *client;
@end

@implementation A4LibboxBridge

- (NSString *)startWithProvider:(NEPacketTunnelProvider *)provider config:(NSString *)config {
    self.provider = provider;
    NSURL *container = [[NSFileManager defaultManager] containerURLForSecurityApplicationGroupIdentifier:A4AppGroup];
    if (!container) return @"App Group container is unavailable";
    NSURL *base = [container URLByAppendingPathComponent:@"A4VPN" isDirectory:YES];
    NSURL *working = [base URLByAppendingPathComponent:@"Working" isDirectory:YES];
    NSURL *temp = [base URLByAppendingPathComponent:@"Temp" isDirectory:YES];
    NSFileManager *fm = NSFileManager.defaultManager;
    NSError *error = nil;
    for (NSURL *url in @[base, working, temp]) {
        if (![fm createDirectoryAtURL:url withIntermediateDirectories:YES attributes:nil error:&error]) return error.localizedDescription;
    }

    LibboxSetupOptions *setup = [[LibboxSetupOptions alloc] init];
    setup.basePath = base.path;
    setup.workingPath = working.path;
    setup.tempPath = temp.path;
    setup.crashReportSource = @"A4VPN.NetworkExtension";
    setup.platformMetadata = @"{}";
    setup.commandServerListenPort = 0;
    setup.commandServerSecret = @"";
    setup.logMaxLines = 2000;
    setup.appVersion = [[NSBundle.mainBundle infoDictionary][@"CFBundleShortVersionString"] description] ?: @"1.0";
    setup.appMarketingVersion = setup.appVersion;
    setup.debug = NO;
    setup.oomKillerEnabled = YES;
    setup.oomKillerDisabled = NO;
    setup.oomMemoryLimit = 0;
    setup.powerReportEnabled = NO;
    if (!LibboxSetup(setup, &error)) return error.localizedDescription ?: @"Libbox setup failed";

    self.server = LibboxNewCommandServer(self, self, &error);
    if (!self.server) return error.localizedDescription ?: @"Libbox command server initialization failed";
    if (![self.server start:&error]) return error.localizedDescription ?: @"Libbox command server failed to start";

    LibboxOverrideOptions *override = [[LibboxOverrideOptions alloc] init];
    override.autoRedirect = NO;
    if (![self.server startOrReloadService:config options:override error:&error]) {
        NSString *message = error.localizedDescription ?: @"sing-box service failed to start";
        [self.server closeService:nil];
        [self.server close];
        self.server = nil;
        return message;
    }

    NSUserDefaults *defaults = [[NSUserDefaults alloc] initWithSuiteName:A4AppGroup];
    [defaults setObject:[NSDate date] forKey:@"vpnConnectedAt"];

    LibboxCommandClientOptions *clientOptions = [[LibboxCommandClientOptions alloc] init];
    [clientOptions addCommand:LibboxCommandStatus];
    clientOptions.statusInterval = 1000000000LL;
    self.client = LibboxNewCommandClient(self, clientOptions);
    if (self.client) dispatch_async(dispatch_get_global_queue(QOS_CLASS_UTILITY, 0), ^{ NSError *clientError = nil; [self.client connect:&clientError]; });
    return nil;
}

- (void)stop {
    NSUserDefaults *defaults = [[NSUserDefaults alloc] initWithSuiteName:A4AppGroup];
    [defaults removeObjectForKey:@"vpnConnectedAt"];
    [defaults setBool:NO forKey:@"vpnTrafficAvailable"];
    [defaults setInteger:0 forKey:@"vpnUplinkSpeed"];
    [defaults setInteger:0 forKey:@"vpnDownlinkSpeed"];
    [defaults setInteger:0 forKey:@"vpnUplinkTotal"];
    [defaults setInteger:0 forKey:@"vpnDownlinkTotal"];
    [self.client disconnect:nil];
    self.client = nil;
    [self.server closeService:nil];
    [self.server close];
    self.server = nil;
    self.provider = nil;
}

#pragma mark - LibboxCommandServerHandler
- (BOOL)connectSSHAgent:(int32_t *)ret0_ error:(NSError **)error { if (error) *error = [self error:@"SSH agent forwarding is unavailable on iOS"]; return NO; }
- (LibboxSystemProxyStatus *)getSystemProxyStatus:(NSError **)error { LibboxSystemProxyStatus *status = [[LibboxSystemProxyStatus alloc] init]; status.available = NO; status.enabled = NO; return status; }
- (BOOL)serviceReload:(NSError **)error {
    NSDictionary *configuration = ((NETunnelProviderProtocol *)self.provider.protocolConfiguration).providerConfiguration;
    NSString *config = [configuration[@"configContent"] isKindOfClass:NSString.class] ? configuration[@"configContent"] : nil;
    if (!config) { if (error) *error = [self error:@"Missing tunnel configuration"]; return NO; }
    LibboxOverrideOptions *override = [[LibboxOverrideOptions alloc] init];
    return [self.server startOrReloadService:config options:override error:error];
}
- (BOOL)serviceStop:(NSError **)error { return [self.server closeService:error]; }
- (BOOL)setSystemProxyEnabled:(BOOL)enabled error:(NSError **)error { return YES; }
- (BOOL)triggerNativeCrash:(NSError **)error { if (error) *error = [self error:@"Native crash trigger is disabled"]; return NO; }
- (void)writeDebugMessage:(NSString *)message { NSLog(@"A4VPN Libbox: %@", message ?: @""); }

#pragma mark - LibboxCommandClientHandler
- (void)clearLogs {}
- (void)connected {}
- (void)disconnected:(NSString *)message {}
- (void)initializeClashMode:(id<LibboxStringIterator>)modeList currentMode:(NSString *)currentMode {}
- (void)setDefaultLogLevel:(int32_t)level {}
- (void)updateClashMode:(NSString *)newMode {}
- (void)writeConnectionEvents:(LibboxConnectionEvents *)events {}
- (void)writeGroups:(id<LibboxOutboundGroupIterator>)message {}
- (void)writeLogs:(id<LibboxLogIterator>)messageList {}
- (void)writeOutbounds:(id<LibboxOutboundGroupItemIterator>)message {}
- (void)writeStatus:(LibboxStatusMessage *)message {
    if (!message) return;
    NSUserDefaults *defaults = [[NSUserDefaults alloc] initWithSuiteName:A4AppGroup];
    [defaults setBool:message.trafficAvailable forKey:@"vpnTrafficAvailable"];
    [defaults setInteger:(NSInteger)(message.trafficAvailable ? message.uplink : 0) forKey:@"vpnUplinkSpeed"];
    [defaults setInteger:(NSInteger)(message.trafficAvailable ? message.downlink : 0) forKey:@"vpnDownlinkSpeed"];
    [defaults setInteger:(NSInteger)message.uplinkTotal forKey:@"vpnUplinkTotal"];
    [defaults setInteger:(NSInteger)message.downlinkTotal forKey:@"vpnDownlinkTotal"];
}

#pragma mark - LibboxPlatformInterface
- (BOOL)autoDetectInterfaceControl:(int32_t)fd error:(NSError **)error { return YES; }
- (BOOL)cancelNotification:(NSString *)identifier typeID:(int32_t)typeID error:(NSError **)error { return YES; }
- (BOOL)checkPlatformShell:(NSError **)error { if (error) *error = [self error:@"Platform shell is unavailable on iOS"]; return NO; }
- (void)clearDNSCache {}
- (BOOL)closeDefaultInterfaceMonitor:(id<LibboxInterfaceUpdateListener>)listener error:(NSError **)error { return YES; }
- (BOOL)closeNeighborMonitor:(id<LibboxNeighborUpdateListener>)listener error:(NSError **)error { return YES; }
- (id<LibboxBridgeSession>)createBridge:(LibboxBridgeOptions *)options error:(NSError **)error { if (error) *error = [self error:@"Platform bridge is unavailable on iOS"]; return nil; }
- (LibboxConnectionOwner *)findConnectionOwner:(int32_t)ipProtocol sourceAddress:(NSString *)sourceAddress sourcePort:(int32_t)sourcePort destinationAddress:(NSString *)destinationAddress destinationPort:(int32_t)destinationPort error:(NSError **)error { return nil; }
- (id<LibboxNetworkInterfaceIterator>)getInterfaces:(NSError **)error { return [[A4EmptyNetworkInterfaceIterator alloc] init]; }
- (BOOL)includeAllNetworks { return self.provider.protocolConfiguration.includeAllNetworks; }
- (id<LibboxLocalDNSTransport>)localDNSTransport { return nil; }
- (NSString *)lookupSFTPServer:(NSError **)error { return @""; }
- (LibboxPlatformUser *)lookupUser:(NSString *)username error:(NSError **)error { if (error) *error = [self error:@"User lookup is unavailable on iOS"]; return nil; }
- (id<LibboxShellSession>)openShellSession:(LibboxPlatformUser *)user command:(NSString *)command environ:(id<LibboxStringIterator>)environ term:(NSString *)term rows:(int32_t)rows cols:(int32_t)cols error:(NSError **)error { if (error) *error = [self error:@"Platform shell is unavailable on iOS"]; return nil; }

- (BOOL)openTun:(id<LibboxTunOptions>)options ret0_:(int32_t *)ret0_ error:(NSError **)error {
    NEPacketTunnelProvider *provider = self.provider;
    if (!provider) { if (error) *error = [self error:@"Tunnel provider is unavailable"]; return NO; }
    NEPacketTunnelNetworkSettings *settings = [[NEPacketTunnelNetworkSettings alloc] initWithTunnelRemoteAddress:@"127.0.0.1"];
    settings.MTU = @(MAX(576, [options getMTU]));

    NSMutableArray<NSString *> *v4Addresses = [NSMutableArray array], *v4Masks = [NSMutableArray array];
    id<LibboxRoutePrefixIterator> v4Iterator = [options getInet4Address];
    while ([v4Iterator hasNext]) { LibboxRoutePrefix *prefix = [v4Iterator next]; if (prefix) { [v4Addresses addObject:prefix.address]; [v4Masks addObject:prefix.mask]; } }
    if (v4Addresses.count) {
        NEIPv4Settings *ipv4 = [[NEIPv4Settings alloc] initWithAddresses:v4Addresses subnetMasks:v4Masks];
        if ([options getAutoRoute]) {
            NSMutableArray<NEIPv4Route *> *routes = [NSMutableArray array];
            id<LibboxRoutePrefixIterator> included = [options getInet4RouteAddress];
            while ([included hasNext]) { LibboxRoutePrefix *p = [included next]; if (p) [routes addObject:[[NEIPv4Route alloc] initWithDestinationAddress:p.address subnetMask:p.mask]]; }
            if (!routes.count) [routes addObject:[NEIPv4Route defaultRoute]];
            ipv4.includedRoutes = routes;
            NSMutableArray<NEIPv4Route *> *excluded = [NSMutableArray array];
            id<LibboxRoutePrefixIterator> excludedIterator = [options getInet4RouteExcludeAddress];
            while ([excludedIterator hasNext]) { LibboxRoutePrefix *p = [excludedIterator next]; if (p) [excluded addObject:[[NEIPv4Route alloc] initWithDestinationAddress:p.address subnetMask:p.mask]]; }
            ipv4.excludedRoutes = excluded;
        }
        settings.IPv4Settings = ipv4;
    }

    NSMutableArray<NSString *> *v6Addresses = [NSMutableArray array];
    NSMutableArray<NSNumber *> *v6Prefixes = [NSMutableArray array];
    id<LibboxRoutePrefixIterator> v6Iterator = [options getInet6Address];
    while ([v6Iterator hasNext]) { LibboxRoutePrefix *prefix = [v6Iterator next]; if (prefix) { [v6Addresses addObject:prefix.address]; [v6Prefixes addObject:@(prefix.prefix)]; } }
    if (v6Addresses.count) {
        NEIPv6Settings *ipv6 = [[NEIPv6Settings alloc] initWithAddresses:v6Addresses networkPrefixLengths:v6Prefixes];
        if ([options getAutoRoute]) {
            NSMutableArray<NEIPv6Route *> *routes = [NSMutableArray array];
            id<LibboxRoutePrefixIterator> included = [options getInet6RouteAddress];
            while ([included hasNext]) { LibboxRoutePrefix *p = [included next]; if (p) [routes addObject:[[NEIPv6Route alloc] initWithDestinationAddress:p.address networkPrefixLength:@(p.prefix)]]; }
            if (!routes.count) [routes addObject:[NEIPv6Route defaultRoute]];
            ipv6.includedRoutes = routes;
            NSMutableArray<NEIPv6Route *> *excluded = [NSMutableArray array];
            id<LibboxRoutePrefixIterator> excludedIterator = [options getInet6RouteExcludeAddress];
            while ([excludedIterator hasNext]) { LibboxRoutePrefix *p = [excludedIterator next]; if (p) [excluded addObject:[[NEIPv6Route alloc] initWithDestinationAddress:p.address networkPrefixLength:@(p.prefix)]]; }
            ipv6.excludedRoutes = excluded;
        }
        settings.IPv6Settings = ipv6;
    }

    NSError *dnsError = nil;
    NSMutableArray<NSString *> *dnsServers = [NSMutableArray array];
    id<LibboxStringIterator> dns = [options getDNSServerAddress:&dnsError];
    while ([dns hasNext]) { NSString *address = [dns next]; if (address.length) [dnsServers addObject:address]; }
    if (dnsServers.count) settings.DNSSettings = [[NEDNSSettings alloc] initWithServers:dnsServers];

    dispatch_semaphore_t semaphore = dispatch_semaphore_create(0);
    __block NSError *settingsError = nil;
    [provider setTunnelNetworkSettings:settings completionHandler:^(NSError * _Nullable applyError) { settingsError = applyError; dispatch_semaphore_signal(semaphore); }];
    dispatch_semaphore_wait(semaphore, DISPATCH_TIME_FOREVER);
    if (settingsError) { if (error) *error = settingsError; return NO; }

    NSNumber *fd = [provider.packetFlow valueForKeyPath:@"socket.fileDescriptor"];
    if (!fd || fd.intValue < 0) { if (error) *error = [self error:@"iOS packet-flow file descriptor is unavailable"]; return NO; }
    if (ret0_) *ret0_ = fd.intValue;
    return YES;
}

- (NSString *)readSystemSSHHostKey:(NSError **)error { return @""; }
- (LibboxWIFIState *)readWIFIState { return LibboxNewWIFIState(@"", @""); }
- (void)registerMyInterface:(NSString *)name {}
- (BOOL)sendNotification:(LibboxNotification *)notification error:(NSError **)error { return YES; }
- (BOOL)startDefaultInterfaceMonitor:(id<LibboxInterfaceUpdateListener>)listener error:(NSError **)error { return YES; }
- (BOOL)startNeighborMonitor:(id<LibboxNeighborUpdateListener>)listener error:(NSError **)error { return YES; }
- (NSString *)tailscaleHostname { return @"iOS"; }
- (BOOL)underNetworkExtension { return YES; }
- (BOOL)usePlatformAutoDetectInterfaceControl { return NO; }
- (BOOL)usePlatformBridge { return NO; }
- (BOOL)usePlatformShell { return NO; }

- (NSError *)error:(NSString *)message { return [NSError errorWithDomain:@"A4VPN.Libbox" code:1 userInfo:@{NSLocalizedDescriptionKey: message}]; }
@end
