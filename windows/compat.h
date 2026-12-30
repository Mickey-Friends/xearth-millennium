/* Force-included for Windows builds: what xearth 1.1 expects from Unix. */
#ifndef XEARTH_WINDOWS_COMPAT_H
#define XEARTH_WINDOWS_COMPAT_H

typedef unsigned char u_char;
typedef unsigned short u_short;
typedef unsigned int u_int;
typedef unsigned long u_long;

long xearth_random(void);
void xearth_srandom(unsigned int seed);
#define random() xearth_random()
#define srandom(seed) xearth_srandom(seed)

#endif
