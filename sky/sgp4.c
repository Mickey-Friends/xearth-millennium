/* The near-Earth half of SGP4 (Spacetrack Report #3, as revised by Vallado
 * et al., "Revisiting Spacetrack Report #3", 2006), WGS-72 constants. */
#include "sky.h"
#include <math.h>

#define TWO_PI 6.283185307179586476925
#define RADIANS (TWO_PI / 360)
#define RE 6378.135
#define MU 398600.8
#define J2 0.001082616
#define J3 (-0.00000253881)
#define J4 (-0.00000165597)

int xearth_sgp4(const XEarthElements *el, double unix_time, double position[3])
{
  double xke = 60 / sqrt(RE * RE * RE / MU), j3oj2 = J3 / J2;
  double t = (unix_time - el->epoch) / 60;
  double bstar = el->bstar, ecco = el->eccentricity;
  double inclo = el->inclination * RADIANS, nodeo = el->ascending_node * RADIANS;
  double argpo = el->arg_of_perigee * RADIANS, mo = el->mean_anomaly * RADIANS;
  double kozai = el->mean_motion * TWO_PI / 1440;

  if (!(kozai > TWO_PI / 225) || !(ecco >= 0 && ecco < 1))
    return 0;

  /* mean motion and semi-major axis without the Kozai term */
  double eccsq = ecco * ecco, omeosq = 1 - eccsq, rteosq = sqrt(omeosq);
  double cosio = cos(inclo), sinio = sin(inclo), cosio2 = cosio * cosio;
  double ak = pow(xke / kozai, 2.0 / 3);
  double d1 = 0.75 * J2 * (3 * cosio2 - 1) / (rteosq * omeosq);
  double del = d1 / (ak * ak);
  double adel = ak * (1 - del * del - del * (1.0 / 3 + 134 * del * del / 81));
  del = d1 / (adel * adel);
  double no = kozai / (1 + del);
  double ao = pow(xke / no, 2.0 / 3);
  double po = ao * omeosq, con42 = 1 - 5 * cosio2;
  double con41 = -con42 - 2 * cosio2, posq = po * po, rp = ao * (1 - ecco);

  int simple = rp < 220 / RE + 1;
  double sfour = 78 / RE + 1, qzms = (120 - 78) / RE;
  double qzms24 = qzms * qzms * qzms * qzms;
  double perigee = (rp - 1) * RE;
  if (perigee < 156)
  {
    sfour = perigee < 98 ? 20 : perigee - 78;
    qzms24 = pow((120 - sfour) / RE, 4);
    sfour = sfour / RE + 1;
  }
  double pinvsq = 1 / posq, tsi = 1 / (ao - sfour);
  double eta = ao * ecco * tsi, etasq = eta * eta, eeta = ecco * eta;
  double psisq = fabs(1 - etasq);
  double coef = qzms24 * pow(tsi, 4), coef1 = coef / pow(psisq, 3.5);
  double cc2 = coef1 * no * (ao * (1 + 1.5 * etasq + eeta * (4 + etasq)) +
      0.375 * J2 * tsi / psisq * con41 * (8 + 3 * etasq * (8 + etasq)));
  double cc1 = bstar * cc2;
  double cc3 = ecco > 1e-4 ? -2 * coef * tsi * j3oj2 * no * sinio / ecco : 0;
  double x1mth2 = 1 - cosio2;
  double cc4 = 2 * no * coef1 * ao * omeosq *
      (eta * (2 + 0.5 * etasq) + ecco * (0.5 + 2 * etasq) -
       J2 * tsi / (ao * psisq) *
       (-3 * con41 * (1 - 2 * eeta + etasq * (1.5 - 0.5 * eeta)) +
        0.75 * x1mth2 * (2 * etasq - eeta * (1 + etasq)) * cos(2 * argpo)));
  double cc5 = 2 * coef1 * ao * omeosq *
      (1 + 2.75 * (etasq + eeta) + eeta * etasq);
  double cosio4 = cosio2 * cosio2;
  double temp1 = 1.5 * J2 * pinvsq * no;
  double temp2 = 0.5 * temp1 * J2 * pinvsq;
  double temp3 = -0.46875 * J4 * pinvsq * pinvsq * no;
  double mdot = no + 0.5 * temp1 * rteosq * con41 +
      0.0625 * temp2 * rteosq * (13 - 78 * cosio2 + 137 * cosio4);
  double argpdot = -0.5 * temp1 * con42 +
      0.0625 * temp2 * (7 - 114 * cosio2 + 395 * cosio4) +
      temp3 * (3 - 36 * cosio2 + 49 * cosio4);
  double xhdot1 = -temp1 * cosio;
  double nodedot = xhdot1 + (0.5 * temp2 * (4 - 19 * cosio2) +
      2 * temp3 * (3 - 7 * cosio2)) * cosio;
  double omgcof = bstar * cc3 * cos(argpo);
  double xmcof = ecco > 1e-4 ? -2.0 / 3 * coef * bstar / eeta : 0;
  double nodecf = 3.5 * omeosq * xhdot1 * cc1;
  double t2cof = 1.5 * cc1;
  double xlcof = -0.25 * j3oj2 * sinio * (3 + 5 * cosio) /
      (fabs(cosio + 1) > 1.5e-12 ? 1 + cosio : 1.5e-12);
  double aycof = -0.5 * j3oj2 * sinio;
  double delmo = pow(1 + eta * cos(mo), 3), sinmao = sin(mo);
  double x7thm1 = 7 * cosio2 - 1;

  /* secular gravity and drag */
  double xmdf = mo + mdot * t, argpm = argpo + argpdot * t;
  double mm = xmdf, t2 = t * t;
  double nodem = nodeo + nodedot * t + nodecf * t2;
  double tempa = 1 - cc1 * t, tempe = bstar * cc4 * t, templ = t2cof * t2;
  if (!simple)
  {
    double cc1sq = cc1 * cc1, d2 = 4 * ao * tsi * cc1sq;
    double temp = d2 * tsi * cc1 / 3;
    double d3 = (17 * ao + sfour) * temp;
    double d4 = 0.5 * temp * ao * tsi * (221 * ao + 31 * sfour) * cc1;
    double t3cof = d2 + 2 * cc1sq;
    double t4cof = 0.25 * (3 * d3 + cc1 * (12 * d2 + 10 * cc1sq));
    double t5cof = 0.2 * (3 * d4 + 12 * cc1 * d3 + 6 * d2 * d2 +
        15 * cc1sq * (2 * d2 + cc1sq));
    double delm = xmcof * (pow(1 + eta * cos(xmdf), 3) - delmo);
    double shift = omgcof * t + delm;
    double t3 = t2 * t, t4 = t3 * t;
    mm = xmdf + shift;
    argpm -= shift;
    tempa -= d2 * t2 + d3 * t3 + d4 * t4;
    tempe += bstar * cc5 * (sin(mm) - sinmao);
    templ += t3cof * t3 + t4 * (t4cof + t * t5cof);
  }
  double am = pow(xke / no, 2.0 / 3) * tempa * tempa;
  double em = ecco - tempe;
  if (em >= 1 || em < -0.001)
    return 0;
  if (em < 1e-6)
    em = 1e-6;
  mm += no * templ;
  double xlm = mm + argpm + nodem;
  nodem = fmod(nodem, TWO_PI);
  argpm = fmod(argpm, TWO_PI);
  mm = fmod(fmod(xlm, TWO_PI) - argpm - nodem, TWO_PI);

  /* long period terms and Kepler's equation */
  double axnl = em * cos(argpm);
  double temp = 1 / (am * (1 - em * em));
  double aynl = em * sin(argpm) + temp * aycof;
  double xl = mm + argpm + nodem + temp * xlcof * axnl;
  double u = fmod(xl - nodem, TWO_PI);
  double eo1 = u, step = 1, sineo1 = 0, coseo1 = 1;
  for (int i = 0; i < 10 && fabs(step) >= 1e-12; i++)
  {
    sineo1 = sin(eo1);
    coseo1 = cos(eo1);
    step = (u - aynl * coseo1 + axnl * sineo1 - eo1) /
           (1 - coseo1 * axnl - sineo1 * aynl);
    if (fabs(step) >= 0.95)
      step = step > 0 ? 0.95 : -0.95;
    eo1 += step;
  }

  /* short period terms */
  double ecose = axnl * coseo1 + aynl * sineo1;
  double esine = axnl * sineo1 - aynl * coseo1;
  double el2 = axnl * axnl + aynl * aynl, pl = am * (1 - el2);
  if (pl < 0)
    return 0;
  double rl = am * (1 - ecose), betal = sqrt(1 - el2);
  temp = esine / (1 + betal);
  double sinu = am / rl * (sineo1 - aynl - axnl * temp);
  double cosu = am / rl * (coseo1 - axnl + aynl * temp);
  double su = atan2(sinu, cosu);
  double sin2u = (cosu + cosu) * sinu, cos2u = 1 - 2 * sinu * sinu;
  temp = 1 / pl;
  temp1 = 0.5 * J2 * temp;
  temp2 = temp1 * temp;
  double mrt = rl * (1 - 1.5 * temp2 * betal * con41) +
      0.5 * temp1 * x1mth2 * cos2u;
  su -= 0.25 * temp2 * x7thm1 * sin2u;
  double xnode = nodem + 1.5 * temp2 * cosio * sin2u;
  double xinc = inclo + 1.5 * temp2 * cosio * sinio * cos2u;
  if (mrt < 1)
    return 0;

  double sinsu = sin(su), cossu = cos(su), snod = sin(xnode), cnod = cos(xnode);
  double sini = sin(xinc), cosi = cos(xinc);
  position[0] = mrt * (-snod * cosi * sinsu + cnod * cossu);
  position[1] = mrt * (cnod * cosi * sinsu + snod * cossu);
  position[2] = mrt * (sini * sinsu);
  return 1;
}
