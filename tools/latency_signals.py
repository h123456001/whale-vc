#!/usr/bin/env python3
"""Deterministic 48 kHz mono WAV test signals for route-B latency probes.

Examples:
  python3 tools/latency_signals.py ess --out /tmp/ess.wav
  python3 tools/latency_signals.py speech-burst --out /tmp/burst.wav --manifest /tmp/burst.json --count 8 --gate warm
"""
from __future__ import annotations
import argparse, json, wave
from pathlib import Path
import numpy as np

SR=48000


def write_float_wav(path, audio, sr=SR):
    a=np.asarray(audio,dtype=np.float32).reshape(-1)
    with wave.open(str(path),'wb') as w:
        w.setnchannels(1); w.setsampwidth(4); w.setframerate(sr); w.writeframes(a.astype('<f4').tobytes())


def ess(duration=3.0,start_hz=100.0,end_hz=8000.0,sr=SR,amplitude=.7):
    if duration<=0 or start_hz<=0 or end_hz<=start_hz or end_hz>=sr/2: raise ValueError('invalid ESS settings')
    n=int(round(duration*sr)); t=np.arange(n,dtype=np.float64)/sr
    k=duration/np.log(end_hz/start_hz)
    phase=2*np.pi*start_hz*k*(np.exp(t/k)-1)
    # short raised-cosine ends avoid click in bypass measurement.
    y=amplitude*np.sin(phase)
    ramp=max(1,int(.01*sr)); win=np.ones(n); win[:ramp]=np.sin(np.linspace(0,np.pi/2,ramp))**2; win[-ramp:]=win[:ramp][::-1]
    return (y*win).astype(np.float32)


def _burst(duration=.2,sr=SR,amplitude=.2,seed=0):
    n=int(round(duration*sr)); t=np.arange(n,dtype=np.float64)/sr
    # Voiced harmonic material: 110/220 Hz fundamental and harmonics.
    voiced=sum(np.sin(2*np.pi*110*k*t)/k for k in range(1,9))
    voiced += .5*np.sin(2*np.pi*220*t)
    voiced=voiced/max(1e-9,np.max(np.abs(voiced)))
    y=voiced.copy()
    # Voiceless/plosive onset, 8 ms high-frequency noise burst.
    rng=np.random.default_rng(seed); m=min(n,int(.008*sr))
    if m: y[:m] += .7*rng.normal(size=m)
    # envelope ramps quickly and releases over 20 ms
    env=np.ones(n); r=min(n//2,int(.01*sr)); env[:r]=np.linspace(0,1,r); env[-min(n,int(.02*sr)):]=np.linspace(1,0,min(n,int(.02*sr)))
    return (y*env*amplitude).astype(np.float32)


def speech_bursts(count=8,gate='warm',phase_span_ms=640.0,sr=SR,seed=7,amplitude=.2):
    if count<1 or gate not in ('warm','cold'): raise ValueError('count >=1 and gate warm|cold required')
    gap_ms=300.0 if gate=='warm' else 2000.0
    burst=_burst(sr=sr,amplitude=amplitude,seed=seed)
    rng=np.random.default_rng(seed+1)
    phases=np.linspace(0,phase_span_ms,count,endpoint=True) if count>1 else np.array([0.0])
    # Add phase offset to a cadence that is an integer multiple of 640 ms; each onset
    # has explicit intended phase, while inter-onset silence remains >= selected gate gap.
    # Give every pulse a uniformly spaced target phase while guaranteeing the requested
    # quiet gap despite phase movement. Cadence is a multiple of the 640 ms block cycle.
    required_ms=gap_ms+200.0+phase_span_ms
    cadence_ms=np.ceil(required_ms/640.0)*640.0
    cadence=int(round(cadence_ms*sr/1000)); total=0; pieces=[]; manifest=[]
    for i,phi in enumerate(phases):
        target_phase=int(round(phi*sr/1000))
        onset=i*cadence+target_phase
        if onset>total: pieces.append(np.zeros(onset-total,np.float32))
        pieces.append(burst.copy()); end=onset+len(burst)
        block_phase_ms=((onset*1000/sr) % 640.0)
        manifest.append({'index':i,'kind':'speech-burst','start_sample':onset,'end_sample':end,'start_sec':onset/sr,'end_sec':end/sr,'target_block_phase_ms':float(phi),'block_phase_ms':float(block_phase_ms),'gate_mode':gate})
        total=end
    audio=np.concatenate(pieces) if pieces else np.zeros(0,np.float32)
    # Normalize measured 20ms burst RMS to target .20, preserving peak headroom.
    for item in manifest:
        lo=item['start_sample']; hi=min(item['end_sample'],lo+int(.2*sr))
        chunk=audio[lo:hi].astype(np.float64); rms=np.sqrt(np.mean(chunk*chunk)) if len(chunk) else 0
        target=.20
        if rms>0: audio[lo:hi] *= target/rms
        item['calibrated_rms']=float(np.sqrt(np.mean(audio[lo:hi].astype(np.float64)**2)))
    return audio, {'sample_rate':sr,'channels':1,'signal':'speech-burst','gate_mode':gate,'count':count,'burst_ms':200,'phase_span_ms':phase_span_ms,'bursts':manifest}


def main():
    p=argparse.ArgumentParser(description=__doc__); sub=p.add_subparsers(dest='kind',required=True)
    e=sub.add_parser('ess');e.add_argument('--out',required=True);e.add_argument('--duration',type=float,default=3);e.add_argument('--start-hz',type=float,default=100);e.add_argument('--end-hz',type=float,default=8000)
    b=sub.add_parser('speech-burst');b.add_argument('--out',required=True);b.add_argument('--manifest',required=True);b.add_argument('--count',type=int,default=8);b.add_argument('--gate',choices=['warm','cold'],default='warm');b.add_argument('--seed',type=int,default=7)
    a=p.parse_args()
    if a.kind=='ess':
        audio=ess(a.duration,a.start_hz,a.end_hz);write_float_wav(a.out,audio);print(f'ESS {len(audio)/SR:.3f}s {SR}Hz -> {a.out}')
    else:
        audio,m=speech_bursts(a.count,a.gate,seed=a.seed);write_float_wav(a.out,audio);Path(a.manifest).write_text(json.dumps(m,indent=2));print(f"speech-burst {len(audio)/SR:.3f}s; RMS range {min(x['calibrated_rms'] for x in m['bursts']):.4f}..{max(x['calibrated_rms'] for x in m['bursts']):.4f}; wrote {a.out} and {a.manifest}")
if __name__=='__main__': main()
