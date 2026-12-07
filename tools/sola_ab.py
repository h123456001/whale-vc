#!/usr/bin/env python3
"""Offline SOLA A/B research harness; no application production code is modified.

Window/parameter architecture acknowledges the public design ideas in
shirohata/vc-rs (MIT): https://github.com/shirohata/vc-rs . This is an original
NumPy implementation of the public DSP principles, not copied source.

Examples:
  python3 tools/sola_ab.py --self-test
  python3 tools/sola_ab.py --mode replay --input gen_ola.f32.wav --out-dir /tmp/sola
  python3 tools/sola_ab.py --mode full --input voice.wav --model-dir ... --native-lib-dir ... --out-dir ...
"""
from __future__ import annotations
import argparse, json, math, wave
from pathlib import Path
import numpy as np

OUT_SR = 40000
XF_OUT = 4000


def crossfade_window(fade_len: int) -> np.ndarray:
    if fade_len <= 0:
        raise ValueError("fade_len must be positive")
    n = np.arange(fade_len, dtype=np.float64)
    # 10% flat start, 80% cosine-squared transition, 10% flat end.
    flat = max(1, int(round(fade_len * 0.10)))
    trans = max(1, fade_len - 2 * flat)
    g = np.ones(fade_len, dtype=np.float64)
    g[:flat] = 0.0
    t = np.arange(trans, dtype=np.float64) / max(1, trans - 1)
    g[flat:flat + trans] = np.sin(0.5 * np.pi * t) ** 2
    g[flat + trans:] = 1.0
    return g.astype(np.float32)


def _fft_correlations(ref: np.ndarray, head: np.ndarray, fade_len: int, search_len: int) -> np.ndarray:
    """Vectorized correlations for every candidate offset in closed [0, search_len]."""
    f, s = int(fade_len), int(search_len)
    n = 1 << int(np.ceil(np.log2(max(1, 2 * f + s))))
    a = np.fft.rfft(head[:f + s].astype(np.float64), n=n)
    b = np.fft.rfft(ref[:f][::-1].astype(np.float64), n=n)
    full = np.fft.irfft(a * b, n=n)
    return full[f - 1:f + s]


def sola_search(ref, head, fade_len, search_len, eps=1e-9, corr_floor=0.30,
                silence_rms=1e-4, psola=False, f0=None):
    """Return (delta, correlation, join_kind); search the inclusive range [0, S]."""
    if psola:
        raise NotImplementedError("PSOLA is reserved for a later experiment")
    f, s = int(fade_len), int(search_len)
    if f <= 0 or s < 0 or f + s > XF_OUT:
        raise ValueError(f"fade_len + search_len must be <= {XF_OUT} (got {f}+{s})")
    r=np.asarray(ref,dtype=np.float32).reshape(-1); h=np.asarray(head,dtype=np.float32).reshape(-1)
    if len(r)<f or len(h)<f+s: raise ValueError("ref must cover F and head must cover F+S")
    ref_rms=float(np.sqrt(np.mean(r[:f].astype(np.float64)**2)))
    head_rms=float(np.sqrt(np.mean(h[:f].astype(np.float64)**2)))
    if ref_rms<silence_rms or head_rms<silence_rms: return 0,0.0,"silence"
    if s==0:
        dot=float(np.dot(r[:f].astype(np.float64),h[:f].astype(np.float64)))
        score=float(np.clip(dot/(np.sqrt(np.sum(r[:f].astype(np.float64)**2)*np.sum(h[:f].astype(np.float64)**2))+eps),-1.0,1.0))
        return (0,score,'sola') if score>=corr_floor else (0,score,'low-correlation')
    corr=_fft_correlations(r,h,f,s)
    # float64 prefix sum, including the legal rightmost candidate at offset S.
    prefix=np.concatenate(([0.0],np.cumsum(h[:f+s+1].astype(np.float64)**2,dtype=np.float64)))
    energy=prefix[f:f+s+1]-prefix[:s+1]
    denom=np.sqrt(np.maximum(energy,0.0)*np.sum(r[:f].astype(np.float64)**2)+eps)
    normalized=corr/np.maximum(denom,eps)
    best=int(np.argmax(normalized)); score=float(np.clip(normalized[best],-1.0,1.0))
    if score<corr_floor:return 0,score,"low-correlation"
    return best,score,"sola"


def crossfade(ref, head, fade_len, delta=0):
    g = crossfade_window(fade_len).astype(np.float64)
    r = np.asarray(ref, np.float64)[:fade_len]
    h = np.asarray(head, np.float64)[delta:delta + fade_len]
    if len(r) != fade_len or len(h) != fade_len:
        raise ValueError("not enough samples for crossfade")
    return (r * (1.0 - g) + h * g).astype(np.float32)


class SolaJoiner:
    """Equal-hop SOLA joiner for 25,600-sample blocks with 21,600 hop."""
    def __init__(self, hop_out=21600, fade_len=3400, search_len=480,
                 corr_floor=.30, silence_rms=1e-4, window_kind="sola"):
        h,f,s=int(hop_out),int(fade_len),int(search_len)
        if f<=0: raise ValueError('fade_len must be > 0')
        if s<0: raise ValueError('search_len must be >= 0')
        if f+s>XF_OUT: raise ValueError('fade_len + search_len exceeds XF_OUT')
        if h<f: raise ValueError('hop_out must be >= fade_len')
        if window_kind not in ('sola','onnx_cos'): raise ValueError('window_kind must be sola or onnx_cos')
        self.fade_len=f; self.search_len=s; self.hop_out=h
        self.corr_floor=float(corr_floor); self.silence_rms=float(silence_rms); self.window_kind=window_kind
        self.prev_tail=None; self.timeline_samples=0; self._last_block=None; self._last_kind=None; self._last_delta=0; self._flush_tail=np.zeros(0,np.float32)

    def _window(self):
        if self.window_kind=='sola': return crossfade_window(self.fade_len)
        n=np.arange(self.fade_len,dtype=np.float64)
        return (0.5*(1.0-np.cos(np.pi*n/self.fade_len))).astype(np.float32)

    def push(self, block, final=False):
        b=np.asarray(block,np.float32).reshape(-1); f=self.fade_len; h=self.hop_out; s=self.search_len
        target=min(h,len(b)) if final else h
        if len(b)<target: raise ValueError('block too short for requested hop')
        rms=float(np.sqrt(np.mean(b.astype(np.float64)**2))) if len(b) else 0.0
        self._flush_tail=np.zeros(0,np.float32)
        if rms<self.silence_rms:
            self.prev_tail=None; out=b[:target].copy(); kind='silence'; self.last_join=(0,0.0,kind); self._last_delta=0
            if final and len(b)>target:self._flush_tail=b[target:].copy()
        elif final and target < f and self.prev_tail is not None:
            # A short terminal fragment cannot satisfy a full-F search. Blend
            # exactly the remaining timeline samples and do not invent padding.
            g=self._window()[:target].astype(np.float64)
            out=(self.prev_tail[:target].astype(np.float64)*(1.0-g)+b[:target].astype(np.float64)*g).astype(np.float32)
            kind='sola-tail'; self.last_join=(0,1.0,kind); self._last_delta=0; self.prev_tail=None
            if len(b)>target:self._flush_tail=b[target:].copy()
        elif final and len(b)<h+f and self.prev_tail is not None:
            # For a short last block there is not enough context for a safe
            # search. Keep zero offset and preserve the requested hop exactly.
            d=0;g=self._window().astype(np.float64)
            xf=(self.prev_tail.astype(np.float64)*(1.0-g)+b[:f].astype(np.float64)*g).astype(np.float32)
            out=np.concatenate((xf,b[f:target].copy()))
            kind='sola-final-no-search';self.last_join=(d,0.0,kind);self._last_delta=d
            self.prev_tail=b[target:target+f].copy() if len(b)>=target+f else None
            if len(b)>target:self._flush_tail=b[target:].copy()
        elif self.prev_tail is None:
            out=b[:target].copy(); kind='first'
            self.prev_tail=b[h:h+f].copy() if len(b)>=h+f else None
            self.last_join=(0,1.0,kind); self._last_delta=0
        else:
            max_available=max(0,min(s,len(b)-h-f))
            usable_search=max_available if final else s
            if len(b)<h+f+usable_search: raise ValueError('block lacks overlap/search geometry')
            d,c,kind=sola_search(self.prev_tail,b,f,usable_search,corr_floor=self.corr_floor,silence_rms=self.silence_rms)
            g=self._window().astype(np.float64)
            xf=(self.prev_tail.astype(np.float64)*(1.0-g)+b[d:d+f].astype(np.float64)*g).astype(np.float32)
            body=b[d+f:min(d+h,len(b))].copy()
            out=np.concatenate((xf,body))
            if not final and len(out)!=h: raise AssertionError('SOLA output must equal hop_out')
            self.prev_tail=b[d+h:d+h+f].copy() if len(b)>=d+h+f else None
            if final and len(b)>target:self._flush_tail=b[d+target:].copy()
            self.last_join=(d,c,kind); self._last_delta=d
        self.timeline_samples+=len(out); self._last_block=b.copy(); self._last_kind=kind
        return out,kind

    def flush(self, timeline_end=None):
        """Emit only requested remaining tail samples; never fabricate a zero-padded tail."""
        if timeline_end is None: timeline_end=self.timeline_samples
        remaining=max(0,int(timeline_end)-self.timeline_samples)
        if remaining<=0:return np.zeros(0,np.float32)
        if len(self._flush_tail):
            tail=self._flush_tail[:remaining].copy();self._flush_tail=self._flush_tail[len(tail):]
        elif self._last_block is not None:
            start=self.hop_out+self._last_delta
            tail=self._last_block[start:start+remaining].copy()
        else:return np.zeros(0,np.float32)
        if not len(tail): return np.zeros(0,np.float32)
        if len(tail)>remaining:tail=tail[:remaining]
        self.timeline_samples+=len(tail)
        return tail


def _wav_read(path):
    with wave.open(str(path), 'rb') as w:
        sr, channels, width, n = w.getframerate(), w.getnchannels(), w.getsampwidth(), w.getnframes()
        raw = w.readframes(n)
    if width == 4:
        a = np.frombuffer(raw, '<f4').copy()
    elif width == 2:
        a = np.frombuffer(raw, '<i2').astype(np.float32) / 32768.0
    else:
        raise ValueError('WAV must be float32 or PCM16')
    if channels > 1: a = a.reshape(-1, channels).mean(axis=1)
    return sr, a.astype(np.float32)


def _wav_write(path, samples, sr=OUT_SR):
    a = np.asarray(samples, np.float32).reshape(-1)
    with wave.open(str(path), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(4); w.setframerate(sr); w.writeframes(a.astype('<f4').tobytes())


def _self_test():
    # Import the real onnx_role module used as replay oracle (inference not invoked).
    import importlib.util
    oracle_path=Path(__file__).resolve().parents[1]/'android/app/src/main/python/onnx_role.py'
    import sys
    if str(oracle_path.parent) not in sys.path: sys.path.insert(0,str(oracle_path.parent))
    spec=importlib.util.spec_from_file_location('onnx_role_sola_oracle',oracle_path)
    oracle=importlib.util.module_from_spec(spec)
    try: spec.loader.exec_module(oracle)
    except Exception as e: raise RuntimeError(f'cannot import onnx_role oracle: {e}') from e
    assert hasattr(oracle,'_add_block') and hasattr(oracle,'_emit_final')
    # Minimal direct oracle sanity: identical overlapping blocks passed through
    # real _add_block/_emit_final remain finite and non-empty.
    class _OracleRole:
        def block(self, blk, start16): return np.asarray(blk,dtype=np.float32)
    oracle._ROLE=_OracleRole(); oracle._OUT=np.zeros(0,np.float32); oracle._WS=np.zeros(0,np.float32)
    oracle._OUT_BASE=0; oracle._EMIT=0; oracle._POS=0; oracle._END=51200; oracle._BLOCK_FAILS=0
    oracle._GAMMA=None; oracle._EQ=None; oracle.XF_OUT=4000
    z=np.sin(2*np.pi*110*np.arange(25600)/OUT_SR).astype(np.float32)
    oracle._add_block(z,0); oracle._POS=21600; oracle._add_block(z,21600)
    oracle_output=oracle._emit_final(force=True)
    assert len(oracle_output)>0 and np.isfinite(np.frombuffer(oracle_output,dtype=np.float32)).all()
    # E1 sanity oracle: with identical candidate alignment (delta=0), native
    # fixed OLA and the SOLA-wrapped _add_block path must be bit-identical.
    rng_oracle=np.random.default_rng(110)
    b0=rng_oracle.normal(0,.1,25600).astype(np.float32)
    b1=rng_oracle.normal(0,.1,25600).astype(np.float32); b1[:4000]=b0[21600:25600]
    ola_fixed_raw,_,_=_run_native_ola(oracle,[b0,b1],21600,17280,4000,0,False,native_fade=4000)
    ola_sola_raw,join_records,_=_run_native_ola(oracle,[b0,b1],21600,17280,4000,0,True,window_kind='onnx_cos')
    # _run_native_ola already applies the complete production post chain + flush.
    # Compare those final arrays directly; a second processor pass is not valid.
    ola_fixed=ola_fixed_raw; ola_sola=ola_sola_raw
    assert len(ola_fixed)==len(ola_sola)
    diff=float(np.max(np.abs(ola_fixed-ola_sola))) if len(ola_fixed) else float('inf')
    corr_oracle=float(np.corrcoef(ola_fixed,ola_sola)[0,1]) if len(ola_fixed)>1 else 0.0
    assert diff<=1e-6 and corr_oracle>=.999999 and join_records[1]['sola_offset']==0, (diff,corr_oracle,join_records)
    f, s = 3400, 480
    t = np.arange(f + s) / OUT_SR
    x = (0.2 * np.sin(2*np.pi*110*t)).astype(np.float32)
    d, c, kind = sola_search(x[:f], x, f, s)
    assert d == 0 and c >= .999999 and kind == 'sola'
    assert len(crossfade(x[:f], x, f)) == f
    rng=np.random.default_rng(3)
    source=(np.sin(2*np.pi*120*np.arange(f+s)/OUT_SR)+.3*rng.normal(size=f+s)).astype(np.float32)
    offset=37
    head=(.3*rng.normal(size=f+s)).astype(np.float32)
    head[offset:offset+f]=source[:f]
    d,c,k=sola_search(source,head,f,s)
    assert d == offset and c > .99, (d,c,k)
    print(f'SOLA self-test PASS: sine oracle delta=0; planted offset=37; native_OLA max_abs_diff={diff:.2g}, corr={corr_oracle:.9f}')


def _load_onnx_role():
    import importlib.util, sys
    p=Path(__file__).resolve().parents[1]/'android/app/src/main/python/onnx_role.py'
    if str(p.parent) not in sys.path: sys.path.insert(0,str(p.parent))
    spec=importlib.util.spec_from_file_location('onnx_role_sola_oracle',p)
    mod=importlib.util.module_from_spec(spec); spec.loader.exec_module(mod)
    return mod,p


def _postprocess_stream(mod, global_audio, total_samples, chunk_samples=21600):
    """Match production emission cadence: StreamGamma -> StreamEQ -> per-emit limiter."""
    py_dir=str(Path(__file__).resolve().parents[1]/'android/app/src/main/python')
    if py_dir not in __import__('sys').path: __import__('sys').path.insert(0,py_dir)
    try:
        import p9_gamma
        gamma=p9_gamma.StreamGamma()
    except Exception: gamma=None
    try:
        import eq_fix
        eq=eq_fix.StreamEQ()
    except Exception: eq=None
    stages={'global_ola':np.asarray(global_audio,np.float32).copy(),'gamma':np.zeros(0,np.float32),
            'eq':np.zeros(0,np.float32),'final':np.zeros(0,np.float32)}
    ga=stages['global_ola']; gamma_chunks=[];eq_chunks=[];final_chunks=[]
    # _emit_final is called after each inferred block, so replay exactly that
    # hop cadence; limiting one whole concatenated waveform changes the result.
    for start in range(0,len(ga),max(1,int(chunk_samples))):
        seg=ga[start:start+chunk_samples]
        g=gamma.process(seg) if gamma is not None else seg
        if len(g):gamma_chunks.append(g.astype(np.float32,copy=False))
        e=eq.process(g) if eq is not None else g
        if len(e):
            eq_chunks.append(e.astype(np.float32,copy=False))
            final_chunks.append(_limit_audio(e))
    if gamma is not None:
        tail=gamma.flush(int(total_samples))
        if len(tail):
            gamma_chunks.append(tail.astype(np.float32,copy=False))
            tail=eq.process(tail) if eq is not None else tail
            if len(tail):eq_chunks.append(tail.astype(np.float32,copy=False));final_chunks.append(_limit_audio(tail))
    if eq is not None:
        tail2=eq.flush(int(total_samples))
        if len(tail2):eq_chunks.append(tail2.astype(np.float32,copy=False));final_chunks.append(_limit_audio(tail2))
    stages['gamma']=np.concatenate(gamma_chunks) if gamma_chunks else np.zeros(0,np.float32)
    stages['eq']=np.concatenate(eq_chunks) if eq_chunks else np.zeros(0,np.float32)
    stages['final']=np.concatenate(final_chunks) if final_chunks else np.zeros(0,np.float32)
    return stages['final'],stages


def _limit_audio(audio):
    a=np.asarray(audio,np.float32).copy(); peak=float(np.max(np.abs(a))) if len(a) else 0.0
    if peak>.98: a=np.tanh(a*(.98/peak)*1.1)*.98
    return a


def _run_native_ola(mod, blocks, hop_out, end16, fade, search, sola=False, corr_floor=.30,
                    silence_rms=1e-4, native_fade=4000, window_kind='sola'):
    """Run fixed native OLA or equal-hop SOLA through the same post-processing chain."""
    records=[]
    if sola:
        joiner=SolaJoiner(hop_out,fade,search,corr_floor,silence_rms,window_kind)
        chunks=[]
        for i,b in enumerate(blocks):
            out,kind=joiner.push(b)
            if len(out):chunks.append(out)
            d,c,k=joiner.last_join
            records.append({'blk':i,'sola_offset':d,'max_offset':search,'correlation':c,'crossfade_len':fade,'join_kind':k})
        residual=joiner.flush(end16*40000//16000)
        if len(residual):chunks.append(residual)
        global_audio=np.concatenate(chunks) if chunks else np.zeros(0,np.float32)
        timeline_end=int(round(end16*40000/16000))
        final,stages=_postprocess_stream(mod,global_audio,timeline_end)
        return final,records,stages

    class StubRole:
        def __init__(self,data):self.data=list(data);self.i=0
        def block(self,blk,start16):b=self.data[self.i];self.i+=1;return b.copy()
    mod._ROLE=StubRole(blocks); mod._OUT=np.zeros(0,np.float32); mod._WS=np.zeros(0,np.float32)
    mod._OUT_BASE=0;mod._EMIT=0;mod._POS=0;mod._END=end16;mod._BLOCK_FAILS=0
    mod.XF_OUT=native_fade;mod._GAMMA=None;mod._EQ=None
    mod._STAGE_PROBE={k:[] for k in ('global_ola','gamma','eq','final')}
    try:
        import p9_gamma;mod._GAMMA=p9_gamma.StreamGamma()
    except Exception:pass
    try:
        import eq_fix;mod._EQ=eq_fix.StreamEQ()
    except Exception:pass
    outputs=[]
    for i,b in enumerate(blocks):
        start16=i*int(round(hop_out*16000/40000));mod._POS=start16
        mod._add_block(b,start16);chunk=mod._emit_final()
        if chunk:outputs.append(np.frombuffer(chunk,dtype=np.float32).copy())
    tail=mod._emit_final(force=True)
    if tail:outputs.append(np.frombuffer(tail,dtype=np.float32).copy())
    total40=int(round(end16*40000/16000))
    if mod._GAMMA is not None:
        gtail=mod._GAMMA.flush(total40)
        if len(gtail):
            if mod._EQ is not None:gtail=mod._EQ.process(gtail)
            if len(gtail):outputs.append(_limit_audio(gtail))
    if mod._EQ is not None:
        etail=mod._EQ.flush(total40)
        if len(etail):outputs.append(_limit_audio(etail))
    audio=np.concatenate(outputs) if outputs else np.zeros(0,np.float32)
    stages={k:(np.concatenate(v) if v else np.zeros(0,np.float32)) for k,v in mod._STAGE_PROBE.items()}
    stages['final']=audio
    return audio,records,stages


def _seam_metrics(x):
    a=np.asarray(x,np.float64)
    if len(a)<2:return {f'M{i}':0.0 for i in range(1,8)}
    d=np.diff(a); rms=float(np.sqrt(np.mean(a*a)))
    return {'M1_peak_abs':float(np.max(np.abs(a))),'M2_rms':rms,'M3_peak_sample_jump':float(np.max(np.abs(d))),'M4_mean_abs_jump':float(np.mean(np.abs(d))),'M5_crest_factor':float(np.max(np.abs(a))/(rms+1e-12)),'M6_clipped_fraction':float(np.mean(np.abs(a)>=.98)),'M7_dc_offset':float(np.mean(a))}


def _seam_window_metrics(audio, boundary_samples, sr=OUT_SR, radius_ms=10.0):
    a=np.asarray(audio,np.float64).reshape(-1); radius=max(1,int(round(sr*radius_ms/1000)))
    seam_jumps=[]; seam_abs=[]; interior_abs=[]
    for boundary in boundary_samples:
        b=int(boundary)
        if b<=0 or b>=len(a):continue
        lo=max(0,b-radius);hi=min(len(a),b+radius)
        local=np.diff(a[lo:hi])
        if len(local):seam_jumps.append(float(np.max(np.abs(local))))
        left=np.diff(a[max(0,b-4*radius):max(0,b-radius)])
        right=np.diff(a[min(len(a),b+radius):min(len(a),b+4*radius)])
        interior=np.concatenate((left,right))
        if len(interior):interior_abs.extend(np.abs(interior).tolist())
        if len(local):seam_abs.extend(np.abs(local).tolist())
    seam_peak=float(max(seam_jumps)) if seam_jumps else 0.0
    seam_mean=float(np.mean(seam_abs)) if seam_abs else 0.0
    interior_mean=float(np.mean(interior_abs)) if interior_abs else 0.0
    return {'seam_peak_jump':seam_peak,'seam_mean_abs_jump':seam_mean,'interior_mean_abs_jump':interior_mean,
            'seam_to_interior_ratio':float(seam_mean/(interior_mean+1e-12)),'n_seams':len(seam_jumps),'radius_ms':radius_ms}


def run_replay(args):
    """Replay 40k generator blocks through native fixed OLA and equal-hop SOLA."""
    if not args.input: raise ValueError('--mode replay requires --input gen_ola.f32.wav')
    sr,audio=_wav_read(args.input)
    if sr!=OUT_SR: raise ValueError(f'input must be {OUT_SR} Hz, got {sr}')
    mod,p=_load_onnx_role(); fade=int(round(args.fade_ms*OUT_SR/1000)); search=int(round(args.search_ms*OUT_SR/1000))
    if fade+search>XF_OUT: raise ValueError('fade_len + search_len exceeds XF_OUT=4000')
    block=25600; hop_out=21600
    captured=[audio[i:i+block] for i in range(0,len(audio),block)]
    if not captured: raise ValueError('input contains no blocks')
    # Both arms share one exact timeline: earlier blocks contribute one hop;
    # the terminal raw block contributes its captured tail, capped at hop + fade.
    timeline_end=(len(captured)-1)*hop_out+min(len(captured[-1]),hop_out+fade)
    end16=int(round(timeline_end*16000/OUT_SR))
    fixed_blocks=[np.pad(b,(0,max(0,block-len(b))))[:block].astype(np.float32) for b in captured]
    fixed,_,fixed_stages=_run_native_ola(mod,fixed_blocks,hop_out,end16,fade,search,False,args.corr_floor,args.silence_rms)
    # SOLA operates on the same generator blocks; its final partial block is
    # emitted only through the exact remaining timeline, no synthetic tail zeros.
    joiner=SolaJoiner(hop_out,fade,search,args.corr_floor,args.silence_rms)
    chunks=[];stats=[]
    for i,b in enumerate(captured):
        block_data=np.asarray(b,np.float32)
        if i<len(captured)-1 and len(block_data)<block: block_data=np.pad(block_data,(0,block-len(block_data)))
        out_block,kind=joiner.push(block_data,final=(i==len(captured)-1))
        chunks.append(out_block)
        d,c,_=joiner.last_join
        stats.append({'blk':i,'sola_offset':d,'max_offset':search,'correlation':c,'crossfade_len':fade,'join_kind':kind})
    # SOLA consumes final_delta source samples while aligning the terminal block.
    final_delta=int(stats[-1]['sola_offset']) if stats else 0
    sola_timeline_end=max(0,timeline_end-final_delta)
    residual=joiner.flush(sola_timeline_end)
    if len(residual):chunks.append(residual)
    sola_global=np.concatenate(chunks) if chunks else np.zeros(0,np.float32)
    sola_global=sola_global[:sola_timeline_end]
    sola_final,sola_stages=_postprocess_stream(mod,sola_global,sola_timeline_end)
    effective_timeline=min(sola_timeline_end,len(sola_final),len(fixed))
    fixed=fixed[:effective_timeline]; sola=sola_final[:effective_timeline]
    mod.XF_OUT=4000
    out=Path(args.out_dir); out.mkdir(parents=True,exist_ok=True)
    _wav_write(out/'fixed.wav',fixed); _wav_write(out/'sola.wav',sola)
    kinds={k:sum(1 for x in stats if x['join_kind']==k) for k in ('sola','silence','low-correlation','first')}
    active=[x['correlation'] for x in stats if x['join_kind'] in ('sola','low-correlation')]
    active_summary={'n':len(active),'mean_correlation':float(np.mean(active)) if active else None,
                    'p10_correlation':float(np.percentile(active,10)) if active else None,
                    'min_correlation':float(np.min(active)) if active else None}
    summary={'n':len(stats),'join_kind_counts':kinds,'active_summary':active_summary}
    (out/'sola_params.json').write_text(json.dumps({'sample_rate':OUT_SR,'fade_ms':args.fade_ms,'fade_len':fade,'search_ms':args.search_ms,'search_len':search,'mode':'replay','input':str(args.input),'onnx_role_path':str(p),'block_samples':25600,'hop_out':hop_out,'nominal_timeline_end':timeline_end,'effective_timeline_end':effective_timeline,'final_sola_offset':final_delta,'implementation':'fixed arm uses native onnx_role._add_block/_emit_final; SOLA arm equal-hop joiner with same post chain'},indent=2))
    (out/'join_stats.json').write_text(json.dumps({'boundaries':stats,'summary':summary},indent=2))
    seams=[k*hop_out for k in range(1,len(captured)) if k*hop_out<effective_timeline]
    seam_metrics={'global_ola':{'fixed':_seam_metrics(fixed_stages.get('global_ola',fixed)),'sola':_seam_metrics(sola_stages['global_ola'])},
                  'final':{'fixed':_seam_metrics(fixed_stages.get('final',fixed)),'sola':_seam_metrics(sola)},
                  'local_seams':{'fixed':_seam_window_metrics(fixed,seams),'sola':_seam_window_metrics(sola,seams)}}
    (out/'seam_metrics.json').write_text(json.dumps(seam_metrics,indent=2))
    (out/'report.md').write_text(f"# SOLA A/B replay\n\nInput: `{args.input}`\n\nCaptured blocks: {len(captured)}; fade={fade} ({args.fade_ms} ms); search={search} ({args.search_ms} ms).\n\nNo model inference or real-device measurements were run. Blind-listening checklist: (1) randomize labels; (2) listen for clicks, pitch shifts and consonant smearing; (3) log preference without seeing condition.\n")
    return {'blocks':len(captured),'join_stats':summary}


def run_full(args):
    """Run expensive CPU/ORT inference once, then feed the identical raw blocks to both arms."""
    if not args.input or not args.model_dir or not args.native_lib_dir:
        raise ValueError('--mode full requires --input, --model-dir, and --native-lib-dir')
    sr,audio=_wav_read(args.input)
    if sr!=48000:
        n=int(round(len(audio)*48000/sr));audio=np.interp(np.linspace(0,len(audio)-1,n),np.arange(len(audio)),audio).astype(np.float32)
    mod,p=_load_onnx_role();fade=int(round(args.fade_ms*OUT_SR/1000));search=int(round(args.search_ms*OUT_SR/1000))
    if fade+search>XF_OUT:raise ValueError('fade_len + search_len exceeds XF_OUT=4000')
    mod.reset();mod.create(args.model_dir,args.native_lib_dir,use_qnn=False,files_dir=args.model_dir,gamma=True,denoise=False,eq=True)
    raw_blocks=[];old=mod._ROLE.block
    def capture(blk,start16):
        raw=old(blk,start16);raw_blocks.append(np.asarray(raw,np.float32).copy());return raw
    mod._ROLE.block=capture
    for i in range(0,len(audio),960): mod.push(audio[i:i+960].astype('<f4').tobytes())
    mod.flush();mod.reset()
    if not raw_blocks:raise RuntimeError('full-mode input produced no generator blocks')
    # Reuse the exact same inference block sequence in both arms. HOP_OUT is
    # 21,600 samples at 40k (not the 25,600-sample generator block duration).
    hop_out=int(round(mod.HOP_IN/16000*OUT_SR))
    blocks=[np.asarray(b,np.float32) for b in raw_blocks]
    timeline_end=min((len(blocks)-1)*hop_out+len(blocks[-1]),int(round(len(audio)*OUT_SR/48000)))
    fixed,_,fixed_stages=_run_native_ola(mod,blocks,hop_out,int(round(timeline_end*16000/OUT_SR)),fade,search,False,args.corr_floor,args.silence_rms,native_fade=4000)
    joiner=SolaJoiner(hop_out,fade,search,args.corr_floor,args.silence_rms);pieces=[];records=[]
    for i,b in enumerate(blocks):
        y,kind=joiner.push(b,final=(i==len(blocks)-1));pieces.append(y)
        d,c,k=joiner.last_join;records.append({'blk':i,'sola_offset':d,'max_offset':search,'correlation':c,'crossfade_len':fade,'join_kind':kind})
    final_delta=int(records[-1]['sola_offset']) if records else 0
    sola_timeline_end=max(0,timeline_end-final_delta)
    residual=joiner.flush(sola_timeline_end)
    if len(residual):pieces.append(residual)
    raw_sola=np.concatenate(pieces) if pieces else np.zeros(0,np.float32)
    raw_sola=raw_sola[:sola_timeline_end]
    sola,sola_stages=_postprocess_stream(mod,raw_sola,sola_timeline_end)
    effective_timeline=min(sola_timeline_end,len(sola),len(fixed))
    fixed=fixed[:effective_timeline];sola=sola[:effective_timeline]
    out=Path(args.out_dir);out.mkdir(parents=True,exist_ok=True);_wav_write(out/'fixed.wav',fixed);_wav_write(out/'sola.wav',sola)
    kinds={k:sum(1 for r in records if r['join_kind']==k) for k in ('sola','silence','low-correlation','first')}
    corr=[r['correlation'] for r in records if r['join_kind'] in ('sola','low-correlation')]
    active={'n':len(corr),'mean_correlation':float(np.mean(corr)) if corr else None,
            'p10_correlation':float(np.percentile(corr,10)) if corr else None,
            'min_correlation':float(np.min(corr)) if corr else None}
    (out/'sola_params.json').write_text(json.dumps({'mode':'full','sample_rate':OUT_SR,'fade_ms':args.fade_ms,'fade_len':fade,'search_ms':args.search_ms,'search_len':search,'nominal_timeline_end':timeline_end,'effective_timeline_end':effective_timeline,'final_sola_offset':final_delta,'model_dir':args.model_dir,'native_lib_dir':args.native_lib_dir,'use_qnn':False,'onnx_role_path':str(p)},indent=2))
    (out/'join_stats.json').write_text(json.dumps({'boundaries':records,'summary':{'n':len(records),'join_kind_counts':kinds,'active_summary':active}},indent=2))
    seams=[k*hop_out for k in range(1,len(blocks)) if k*hop_out<effective_timeline]
    (out/'seam_metrics.json').write_text(json.dumps({'global_ola':{'fixed':_seam_metrics(fixed_stages.get('global_ola',fixed)),'sola':_seam_metrics(sola_stages['global_ola'])},'final':{'fixed':_seam_metrics(fixed_stages.get('final',fixed)),'sola':_seam_metrics(sola)},'local_seams':{'fixed':_seam_window_metrics(fixed,seams),'sola':_seam_window_metrics(sola,seams)}},indent=2))
    (out/'report.md').write_text(f"# SOLA A/B full-chain\n\nInput: `{args.input}`\n\nCPU/ORT full chain; model reset before each arm. No real-device measurements are implied.\n")
    return {'fixed_samples':len(fixed),'sola_samples':len(sola),'joins':len(records)}


def main():
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--self-test',action='store_true'); ap.add_argument('--mode',choices=['replay','full'],default='replay')
    ap.add_argument('--input'); ap.add_argument('--out-dir',default='sola_ab_out'); ap.add_argument('--model-dir'); ap.add_argument('--native-lib-dir')
    ap.add_argument('--fade-ms',type=float,default=85); ap.add_argument('--search-ms',type=float,default=12)
    ap.add_argument('--corr-floor',type=float,default=.30); ap.add_argument('--silence-rms',type=float,default=1e-4)
    args=ap.parse_args()
    if args.self_test: _self_test(); return
    result=run_full(args) if args.mode=='full' else run_replay(args)
    print(json.dumps(result,indent=2))
if __name__=='__main__': main()
