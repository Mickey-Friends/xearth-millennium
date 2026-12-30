/* random() as glibc computes it (its default, degree 31 generator), so a
 * given seed puts the stars where the Unix builds put them. rand() in the
 * Windows C library has only 15 bits. */
#include <stdint.h>

static uint32_t state[34];
static unsigned at;

void xearth_srandom(unsigned int seed);

long xearth_random(void)
{
  uint32_t v;
  if (!state[0])
    xearth_srandom(1);
  v = state[(at + 3) % 34] + state[(at + 31) % 34];
  state[at % 34] = v;
  at = (at + 1) % 34;
  return (long) (v >> 1);
}

void xearth_srandom(unsigned int seed)
{
  int i;
  state[0] = seed ? seed : 1;
  for (i = 1; i < 31; i++)
  {
    int64_t next = 16807LL * (int32_t) state[i - 1] % 2147483647;
    state[i] = (uint32_t) (next < 0 ? next + 2147483647 : next);
  }
  for (; i < 34; i++)
    state[i] = state[i - 31];
  at = 0;
  for (i = 0; i < 310; i++)
    xearth_random();
}
