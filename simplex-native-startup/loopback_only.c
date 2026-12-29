#define _GNU_SOURCE
#include <dlfcn.h>
#include <errno.h>
#include <sys/types.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <unistd.h>
#include <stdint.h>
#include <stdio.h>
static unsigned long denied=0;
unsigned long blocked_count(void){return __atomic_load_n(&denied,__ATOMIC_RELAXED);}
static int local(const struct sockaddr *s){if(!s)return 1;if(s->sa_family==AF_UNIX)return 1;if(s->sa_family==AF_INET){const struct sockaddr_in *a=(void*)s;return (ntohl(a->sin_addr.s_addr)>>24)==127;}if(s->sa_family==AF_INET6){const struct sockaddr_in6 *a=(void*)s;return IN6_IS_ADDR_LOOPBACK(&a->sin6_addr)||(IN6_IS_ADDR_V4MAPPED(&a->sin6_addr)&&a->sin6_addr.s6_addr[12]==127);}return 0;}
static int deny(void){__atomic_add_fetch(&denied,1,__ATOMIC_RELAXED);errno=EACCES;return -1;}
int connect(int fd,const struct sockaddr *s,socklen_t n){static int(*f)(int,const struct sockaddr*,socklen_t);if(!f)f=dlsym(RTLD_NEXT,"connect");return local(s)?f(fd,s,n):deny();}
ssize_t sendto(int fd,const void*p,size_t n,int flags,const struct sockaddr*s,socklen_t l){static ssize_t(*f)(int,const void*,size_t,int,const struct sockaddr*,socklen_t);if(!f)f=dlsym(RTLD_NEXT,"sendto");return local(s)?f(fd,p,n,flags,s,l):deny();}
ssize_t sendmsg(int fd,const struct msghdr*m,int flags){static ssize_t(*f)(int,const struct msghdr*,int);if(!f)f=dlsym(RTLD_NEXT,"sendmsg");return local((const struct sockaddr*)m->msg_name)?f(fd,m,flags):deny();}
__attribute__((destructor)) static void final_count(void){fprintf(stderr,"NON_LOOPBACK_ATTEMPTS_DENIED=%lu\n",denied);}
