#!/usr/bin/env python3
"""Offline end-to-end audio latency analysis (no device I/O).

Examples:
  python3 tools/latency_probe.py --ref ref.wav --rec rec.wav --out-dir out
  python3 tools/latency_probe.py --mode ess --ref ess.wav --rec ess_recorded.wav --out-dir out
"""
from __future__ import annotations
import argparse,json,wave
from pathlib import Path
import numpy as np


def read_wav(path):
    with wave.open(str(path),'rb') as w:
        sr,nch,width,n=w.getframerate(),w.getnchannels(),w.getsampwidth(),w.getnframes(); raw=w.readframes(n)
    if width==4:a=np.frombuffer(raw,'<f4').copy()
    elif width==2:a=np.frombuffer(raw,'<i2').astype(np.float32)/32768
    else:raise ValueError('WAV must be float32 or PCM16')
    if nch>1:a=a.reshape(-1,nch).mean(axis=1)
    return sr,a.astype(np.float32)


def envelope(x,sr,window_ms=5.0,step_ms=1.0):
    a=np.asarray(x,np.float64); w=max(1,int(round(sr*window_ms/1000))); step=max(1,int(round(sr*step_ms/1000)))
    if len(a)<w:return np.zeros(0,np.float64),step/sr
    starts=np.arange(0,len(a)-w+1,step)
    # RMS -> log domain dB, bounded away from -inf.
    cs=np.concatenate(([0.0],np.cumsum(a*a,dtype=np.float64)))
    rms=np.sqrt(np.maximum(0,(cs[starts+w]-cs[starts])/w))
    db=20*np.log10(np.maximum(rms,1e-4))
    return db,step/sr


def _parabolic(y,i):
    if i<=0 or i>=len(y)-1:return 0.0
    a,b,c=float(y[i-1]),float(y[i]),float(y[i+1]); den=a-2*b+c
    return 0.0 if abs(den)<1e-12 else float(np.clip(.5*(a-c)/den,-1,1))


def stream_delay(ref,rec,sr,window_ms=5,step_ms=.5,max_delay_ms=3000):
    a,dt=envelope(ref,sr,window_ms,step_ms); b,_=envelope(rec,sr,window_ms,step_ms)
    if len(a)<3 or len(b)<3:raise ValueError('signals too short for envelope analysis')
    a=(a-np.mean(a))/(np.std(a)+1e-12); b=(b-np.mean(b))/(np.std(b)+1e-12)
    maxlag=min(int(round(max_delay_ms/1000/dt)),len(b)-2)
    # Positive lag means recording is delayed relative to reference.
    scores=[]
    for lag in range(maxlag+1):
        n=min(len(a),len(b)-lag)
        if n<3: scores.append(-1); continue
        aa=a[:n];bb=b[lag:lag+n]
        scores.append(float(np.dot(aa,bb)/(np.linalg.norm(aa)*np.linalg.norm(bb)+1e-12)))
    scores=np.asarray(scores); i=int(np.argmax(scores)); sub=_parabolic(scores,i)
    return {'stream_delay_ms':float((i+sub)*dt*1000),'correlation':float(scores[i]),'lag_frames':i,'subframe_offset':sub,'envelope_step_ms':dt*1000}


def _onset(x,sr,search_start,search_end,threshold=.20):
    lo=max(0,int(search_start)); hi=min(len(x),int(search_end))
    if hi<=lo:return None
    z=np.asarray(x[lo:hi],np.float64); win=max(1,int(.005*sr)); step=max(1,int(.001*sr))
    if len(z)<win:return None
    starts=np.arange(0,len(z)-win+1,step); cs=np.concatenate(([0.0],np.cumsum(z*z,dtype=np.float64)))
    rms=np.sqrt((cs[starts+win]-cs[starts])/win)
    peak=float(np.max(rms))
    if peak<=1e-8:return None
    idx=np.flatnonzero(rms>=peak*threshold)
    return lo+int(starts[idx[0]]) if len(idx) else None


def burst_onsets(ref,rec,sr,manifest,threshold=.20,expected_delay_ms=None,
                 search_before_ms=400,search_after_ms=600):
    """Measure burst onsets in expected-delay-centered, neighbor-clamped windows."""
    bursts=manifest.get('bursts',[])
    refs=[]
    for b in bursts:
        r0=int(b['start_sample']);r1=int(b['end_sample'])
        refs.append(_onset(ref,sr,r0,min(len(ref),r1),threshold))
    rows=[]
    for i,b in enumerate(bursts):
        r_on=refs[i]
        if r_on is None:continue
        if expected_delay_ms is None:
            # A conservative architecture-derived prior keeps a standalone call
            # useful above 942ms while the generous window covers cold/worst cases.
            center=r_on+int(round(942.0*sr/1000))
            before=max(search_before_ms,400);after=max(search_after_ms,2500)
            lo=center-int(before*sr/1000);hi=center+int(after*sr/1000)
            prev=next((refs[j]+int(round(942.0*sr/1000)) for j in range(i-1,-1,-1) if refs[j] is not None),None)
            nxt=next((refs[j]+int(round(942.0*sr/1000)) for j in range(i+1,len(refs)) if refs[j] is not None),None)
            if prev is not None:lo=max(lo,(prev+center)//2+1)
            if nxt is not None:hi=min(hi,(center+nxt)//2)
        else:
            center=r_on+int(round(expected_delay_ms*sr/1000))
            lo=center-int(search_before_ms*sr/1000);hi=center+int(search_after_ms*sr/1000)
            prev=next((refs[j]+int(round(expected_delay_ms*sr/1000)) for j in range(i-1,-1,-1) if refs[j] is not None),None)
            nxt=next((refs[j]+int(round(expected_delay_ms*sr/1000)) for j in range(i+1,len(refs)) if refs[j] is not None),None)
            if prev is not None:lo=max(lo,(prev+center)//2+1)
            if nxt is not None:hi=min(hi,(center+nxt)//2)
        lo=max(0,lo);hi=min(len(rec),hi)
        if hi<=lo:continue
        c_on=_onset(rec,sr,lo,hi,threshold)
        if c_on is None:continue
        rows.append({'index':int(b.get('index',i)),'target_block_phase_ms':float(b.get('target_block_phase_ms',b.get('block_phase_ms',0))),
                     'ref_onset_sample':r_on,'rec_onset_sample':c_on,'search_lo_sample':lo,'search_hi_sample':hi,
                     'expected_delay_ms':expected_delay_ms,'burst_onset_delay_ms':(c_on-r_on)*1000/sr})
    return rows


def stats(values):
    if not values:return {'n':0,'p50_ms':None,'p95_ms':None,'min_ms':None,'max_ms':None}
    a=np.asarray(values,float)
    return {'n':len(a),'p50_ms':float(np.percentile(a,50)),'p95_ms':float(np.percentile(a,95)),'min_ms':float(np.min(a)),'max_ms':float(np.max(a))}


def ess_delay(ref,rec,sr,max_delay_ms=500):
    """ESS bypass delay from broadband waveform correlation peak (sub-sample)."""
    a=np.asarray(ref,np.float64); b=np.asarray(rec,np.float64)
    if len(a)<8 or len(b)<len(a): raise ValueError('ESS recording must contain the complete reference signal')
    a=a-np.mean(a); maxlag=min(int(max_delay_ms*sr/1000),len(b)-len(a))
    # FFT linear cross-correlation over allowed nonnegative delays.
    n=1 << int(np.ceil(np.log2(len(a)+len(b))))
    corr=np.fft.irfft(np.fft.rfft(b,n)*np.fft.rfft(a[::-1],n),n)
    vals=corr[len(a)-1:len(a)+maxlag]
    i=int(np.argmax(vals)); delta=_parabolic(vals,i)
    score=float(vals[i]/(np.linalg.norm(a)*np.linalg.norm(b[i:i+len(a)])+1e-12))
    return {'ess_delay_ms':float((i+delta)*1000/sr),'correlation':score,'lag_samples':i,'subsample_offset':delta}


def analyze(ref,rec,sr,manifest=None,mode='stream',threshold=.2):
    if mode=='ess':
        e=ess_delay(ref,rec,sr)
        return {'mode':'ess','sample_rate':sr,'ess_bypass_delay_ms':e['ess_delay_ms'],'ess_correlation':e['correlation'],'steady_state_stream_delay_ms':None,'burst_onset_delay_ms':stats([]),'burst_onset_by_phase':{},'burst_onset_details':[],'quality_warnings':([] if e['correlation']>=.5 else ['low ESS correlation'])}
    steady=stream_delay(ref,rec,sr)
    expected=steady['stream_delay_ms'] if steady['correlation']>=0.3 else None
    rows=burst_onsets(ref,rec,sr,manifest,threshold,expected_delay_ms=expected) if manifest else []
    phases={}
    for row in rows:
        key=str(int(round(row['target_block_phase_ms'])))
        phases.setdefault(key,[]).append(row['burst_onset_delay_ms'])
    return {'mode':mode,'sample_rate':sr,'steady_state_stream_delay_ms':steady['stream_delay_ms'],'envelope_correlation':steady['correlation'],'envelope_step_ms':steady['envelope_step_ms'],'burst_onset_delay_ms':stats([x['burst_onset_delay_ms'] for x in rows]),'burst_onset_by_phase':{k:stats(v) for k,v in sorted(phases.items(),key=lambda p:float(p[0]))},'burst_onset_details':rows,'quality_warnings':([] if steady['correlation']>=.5 else ['low envelope correlation; steady delay may be unreliable'])}


def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--ref',required=True);p.add_argument('--rec',required=True);p.add_argument('--manifest');p.add_argument('--out-dir',required=True);p.add_argument('--mode',choices=['stream','ess'],default='stream');p.add_argument('--threshold',type=float,default=.2)
    a=p.parse_args();sr,x=read_wav(a.ref);sr2,y=read_wav(a.rec)
    if sr!=sr2:raise SystemExit(f'sample rates differ: {sr} vs {sr2}')
    m=json.load(open(a.manifest)) if a.manifest else None
    result=analyze(x,y,sr,m,a.mode,a.threshold)
    out=Path(a.out_dir);out.mkdir(parents=True,exist_ok=True)
    (out/'e2e_latency_report.json').write_text(json.dumps(result,indent=2))
    if a.mode=='ess':
        lines=['# E2E latency probe','','Mode: ess; sample rate: %d'%sr,'',f"- ess_bypass_delay_ms: {result['ess_bypass_delay_ms']:.3f}",f"- ESS correlation: {result['ess_correlation']:.5f}"]
    else:
        lines=['# E2E latency probe','','Mode: stream; sample rate: %d'%sr,'',f"- steady_state_stream_delay_ms: {result['steady_state_stream_delay_ms']:.3f}",f"- envelope correlation: {result['envelope_correlation']:.5f}",f"- burst_onset_delay_ms: {json.dumps(result['burst_onset_delay_ms'])}",'', '## Per phase']
        lines += [f'- phase {k} ms: {json.dumps(v)}' for k,v in result['burst_onset_by_phase'].items()]
    lines += ['', '## Quality warnings'] + (['- '+x for x in result['quality_warnings']] or ['- none'])
    (out/'e2e_latency_report.md').write_text('\n'.join(lines)+'\n')
    print(json.dumps(result,indent=2))
if __name__=='__main__':main()
