// Test-only socket guard: limit verified upstream CLI + relay to local transport.
#define _GNU_SOURCE
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <dlfcn.h>
#include <errno.h>
#include <string.h>
static int isLoop(const struct sockaddr *a) {
 if(!a) return 0;
 if(a->sa_family==AF_INET) return (ntohl(((const struct sockaddr_in*)a)->sin_addr.s_addr)>>24)==127;
 if(a->sa_family==AF_INET6) return IN6_IS_ADDR_LOOPBACK(&((const struct sockaddr_in6*)a)->sin6_addr);
 return a->sa_family==AF_UNIX || a->sa_family==AF_UNSPEC;
}
int connect(int fd,const struct sockaddr *a,socklen_t n){
 int (*f)(int,const struct sockaddr*,socklen_t)=dlsym(RTLD_NEXT,"connect");
 if(!isLoop(a)){errno=EACCES;return -1;}return f(fd,a,n);
}
int bind(int fd,const struct sockaddr *a,socklen_t n){
 int (*f)(int,const struct sockaddr*,socklen_t)=dlsym(RTLD_NEXT,"bind");
 if(a && a->sa_family==AF_INET && n>=sizeof(struct sockaddr_in)){
  struct sockaddr_in x=*(const struct sockaddr_in*)a;
  if(x.sin_addr.s_addr==htonl(INADDR_ANY)){x.sin_addr.s_addr=htonl(INADDR_LOOPBACK);return f(fd,(struct sockaddr*)&x,sizeof x);}
 }
 if(a && a->sa_family==AF_INET6 && n>=sizeof(struct sockaddr_in6)){
  struct sockaddr_in6 x=*(const struct sockaddr_in6*)a;
  if(IN6_IS_ADDR_UNSPECIFIED(&x.sin6_addr)){inet_pton(AF_INET6,"::ffff:127.0.0.1",&x.sin6_addr);return f(fd,(struct sockaddr*)&x,sizeof x);}
 }
 if(!isLoop(a)){errno=EACCES;return -1;}return f(fd,a,n);
}
