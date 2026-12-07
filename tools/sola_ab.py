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
    # ref is the fixed previous tail; candidate windows in head start at [0, search_len).
    n = 1 << int(np.ceil(np.log2(2 * fade_len + search_len)))
    a = np.fft.rfft(head[:fade_len + search_len - 1].astype(np.float64), n=n)
    b = np.fft.rfft(ref[:fade_len][::-1].astype(np.float64), n=n)
    full = np.fft.irfft(a * b, n=n)
    return full[fade_len - 1:fade_len + search_len - 1]


def sola_search(ref, head, fade_len, search_len, eps=1e-9, corr_floor=0.30,
                silence_rms=1e-4, psola=False, f0=None):
    """Return (delta, correlation, join_kind); ref is F samples, head covers F+S."""
    if psola:
        raise NotImplementedError("PSOLA is reserved for a later experiment")
    f, s = int(fade_len), int(search_len)
    if f <= 0 or s < 0 or f + s > XF_OUT:
        raise ValueError(f"fade_len + search_len must be <= {XF_OUT} (got {f}+{s})")
    r = np.asarray(ref, dtype=np.float32).reshape(-1)
    h = np.asarray(head, dtype=np.float32).reshape(-1)
    if len(r) < f or len(h) < f + s:
        raise ValueError("ref must cover fade_len and head must cover fade_len + search_len")
    if float(np.sqrt(np.mean(r[:f].astype(np.float64) ** 2))) < silence_rms or float(np.sqrt(np.mean(h[:f].astype(np.float64) ** 2))) < silence_rms:
        return 0, 0.0, "silence"
    corr = _fft_correlations(r, h, f, s)
    prefix = np.concatenate(([0.0], np.cumsum(h[:f + s].astype(np.float64) ** 2, dtype=np.float64)))
    energy = prefix[f:f + s] - prefix[:s]
    denom = np.sqrt(np.maximum(energy, 0.0) * np.sum(r[:f].astype(np.float64) ** 2) + eps)
    normalized = corr / np.maximum(denom, eps)
    best = int(np.argmax(normalized))
    score = float(np.clip(normalized[best], -1.0, 1.0))
    if score < corr_floor:
        return 0, score, "low-correlation"
    return best, score, "sola"


def crossfade(ref, head, fade_len, delta=0):
    g = crossfade_window(fade_len).astype(np.float64)
    r = np.asarray(ref, np.float64)[:fade_len]
    h = np.asarray(head, np.float64)[delta:delta + fade_len]
    if len(r) != fade_len or len(h) != fade_len:
        raise ValueError("not enough samples for crossfade")
    return (r * (1.0 - g) + h * g).astype(np.float32)


class SolaJoiner:
    """Stateful offline seam matcher; silence resets the saved raw tail."""
    def __init__(self, fade_len, search_len, silence_rms=1e-4, corr_floor=.30):
        if fade_len + search_len > XF_OUT: raise ValueError('fade_len + search_len exceeds XF_OUT')
        self.fade_len=int(fade_len); self.search_len=int(search_len)
        self.silence_rms=float(silence_rms); self.corr_floor=float(corr_floor); self.prev_tail=None
    def push(self, block):
        b=np.asarray(block,np.float32).reshape(-1)
        rms=float(np.sqrt(np.mean(b.astype(np.float64)**2))) if len(b) else 0
        if rms < self.silence_rms:
            self.prev_tail=None
            return b.copy(),'silence'
        if self.prev_tail is None:
            self.prev_tail=b[-self.fade_len:].copy()
            return b.copy(),'first'
        ref=self.prev_tail
        d,c,k=sola_search(ref,b,self.fade_len,self.search_len,1e-9,self.corr_floor,self.silence_rms)
        # Store the raw (unweighted) trailing segment, never output-weighted samples.
        self.prev_tail=b[-self.fade_len:].copy()
        return np.concatenate((crossfade(ref,b,self.fade_len,d),b[d+self.fade_len:])),k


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
    b1=rng_oracle.normal(0,.1,25600).astype(np.float32); b1[:3400]=b0[-3400:]
    ola_fixed,_,_=_run_native_ola(oracle,[b0,b1],21600,17280,3400,480,False,native_fade=3400)
    ola_sola,join_records,_=_run_native_ola(oracle,[b0,b1],21600,17280,3400,480,True)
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


def _run_native_ola(mod, blocks, hop_out, end16, fade, search, sola=False, corr_floor=.30, silence_rms=1e-4, native_fade=4000):
    """Exercise the real onnx_role._add_block/_emit_final with a stubbed block() oracle."""
    class StubRole:
        def __init__(self, data): self.data=list(data); self.i=0
        def block(self, blk, start16):
            b=self.data[self.i]; self.i+=1; return b.copy()
    # Reset module-level OLA state only; no model/session/device is created.
    mod._ROLE=StubRole(blocks); mod._OUT=np.zeros(0,np.float32); mod._WS=np.zeros(0,np.float32)
    mod._OUT_BASE=0; mod._EMIT=0; mod._POS=0; mod._END=end16; mod._BLOCK_FAILS=0
    # Fixed arm uses native 100 ms OLA fade; SOLA arm reuses the same native
    # OLA implementation but sets its fade constant to the requested preset.
    mod.XF_OUT = fade if sola else native_fade
    mod._GAMMA=None; mod._EQ=None
    mod._STAGE_PROBE={k:[] for k in ('global_ola','gamma','eq','final')}
    # Exercise the actual stateful post-processing implementations if importable.
    try:
        import p9_gamma; mod._GAMMA=p9_gamma.StreamGamma()
    except Exception: pass
    try:
        import eq_fix; mod._EQ=eq_fix.StreamEQ()
    except Exception: pass
    original=mod._ROLE.block; prev=[None]; records=[]
    if sola:
        def wrapped(blk,start16):
            raw=original(blk,start16); rms=float(np.sqrt(np.mean(raw.astype(np.float64)**2))) if len(raw) else 0
            if rms<silence_rms:
                prev[0]=None; records.append({'blk':mod._ROLE.i-1,'sola_offset':0,'max_offset':search-1,'correlation':0.0,'crossfade_len':fade,'join_kind':'silence'}); return raw
            if prev[0] is None:
                prev[0]=raw[-fade:].copy(); records.append({'blk':mod._ROLE.i-1,'sola_offset':0,'max_offset':search-1,'correlation':1.0,'crossfade_len':fade,'join_kind':'first'}); return raw
            d,c,k=sola_search(prev[0],raw,fade,search,corr_floor=corr_floor,silence_rms=silence_rms)
            # Shift the candidate head left by the measured offset. The real
            # onnx_role._add_block then performs the one and only complementary
            # OLA crossfade using its existing accumulator/weight normalization.
            aligned=raw.copy()
            if d: aligned[:-d]=raw[d:]; aligned[-d:]=0.0
            records.append({'blk':mod._ROLE.i-1,'sola_offset':d,'max_offset':search-1,'correlation':c,'crossfade_len':fade,'join_kind':k})
            prev[0]=raw[-fade:].copy(); return aligned
        mod._ROLE.block=wrapped
    outputs=[]
    for i,b in enumerate(blocks):
        start16=i*int(round(hop_out*16000/40000))
        mod._POS=start16
        mod._add_block(b,start16)
        chunk=mod._emit_final()
        if chunk: outputs.append(np.frombuffer(chunk,dtype=np.float32).copy())
    tail=mod._emit_final(force=True)
    if tail: outputs.append(np.frombuffer(tail,dtype=np.float32).copy())
    audio=np.concatenate(outputs) if outputs else np.zeros(0,np.float32)
    stages={k:(np.concatenate(v) if v else np.zeros(0,np.float32)) for k,v in mod._STAGE_PROBE.items()}
    # Return state to benign empty values; module import is local to this run.
    return audio,records,stages


def _seam_metrics(x):
    a=np.asarray(x,np.float64)
    if len(a)<2:return {f'M{i}':0.0 for i in range(1,8)}
    d=np.diff(a); rms=float(np.sqrt(np.mean(a*a)))
    return {'M1_peak_abs':float(np.max(np.abs(a))),'M2_rms':rms,'M3_peak_sample_jump':float(np.max(np.abs(d))),'M4_mean_abs_jump':float(np.mean(np.abs(d))),'M5_crest_factor':float(np.max(np.abs(a))/(rms+1e-12)),'M6_clipped_fraction':float(np.mean(np.abs(a)>=.98)),'M7_dc_offset':float(np.mean(a))}


def run_replay(args):
    """Replay saved 40 kHz gen_ola blocks through the real onnx_role OLA oracle."""
    if not args.input: raise ValueError('--mode replay requires --input gen_ola.f32.wav')
    sr,audio=_wav_read(args.input)
    if sr!=OUT_SR: raise ValueError(f'input must be {OUT_SR} Hz, got {sr}')
    mod,p=_load_onnx_role(); fade=int(round(args.fade_ms*OUT_SR/1000)); search=int(round(args.search_ms*OUT_SR/1000))
    if fade+search>XF_OUT: raise ValueError('fade_len + search_len exceeds XF_OUT=4000')
    block=25600; blocks=[audio[i:i+block] for i in range(0,len(audio),block)]
    if not blocks: raise ValueError('input contains no blocks')
    # gen_ola stores each generator block contiguously; the production OLA places
    # them at HOP_OUT=21600, so logical output ends after the last placed block.
    blocks=[np.pad(b,(0,max(0,block-len(b))))[:block].astype(np.float32) for b in blocks]
    hop_out=21600
    timeline_end=(len(blocks)-1)*hop_out+min(block,len(audio)-(len(blocks)-1)*block)
    end16=int(round(timeline_end*16000/OUT_SR))
    fixed,_,fixed_stages=_run_native_ola(mod,blocks,hop_out,end16,fade,search,False,args.corr_floor,args.silence_rms)
    sola,stats,sola_stages=_run_native_ola(mod,blocks,hop_out,end16,fade,search,True,args.corr_floor,args.silence_rms)
    mod.XF_OUT=4000
    out=Path(args.out_dir); out.mkdir(parents=True,exist_ok=True)
    fixed=fixed[:timeline_end]; sola=sola[:timeline_end]
    _wav_write(out/'fixed.wav',fixed); _wav_write(out/'sola.wav',sola)
    corr=[x['correlation'] for x in stats]; kinds={k:sum(1 for x in stats if x['join_kind']==k) for k in ('sola','silence','low-correlation','first')}
    summary={'n':len(stats),'mean_correlation':float(np.mean(corr)) if corr else 0,'p10_correlation':float(np.percentile(corr,10)) if corr else 0,'min_correlation':float(np.min(corr)) if corr else 0,'join_kind_counts':kinds}
    (out/'sola_params.json').write_text(json.dumps({'sample_rate':OUT_SR,'fade_ms':args.fade_ms,'fade_len':fade,'search_ms':args.search_ms,'search_len':search,'mode':'replay','input':str(args.input),'onnx_role_path':str(p),'block_samples':block,'hop_out':hop_out,'implementation':'native onnx_role._add_block/_emit_final oracle; no inference'},indent=2))
    (out/'join_stats.json').write_text(json.dumps({'boundaries':stats,'summary':summary},indent=2))
    (out/'seam_metrics.json').write_text(json.dumps({'global_ola':{'fixed':_seam_metrics(fixed_stages.get('global_ola',fixed)),'sola':_seam_metrics(sola_stages.get('global_ola',sola))},'final':{'fixed':_seam_metrics(fixed_stages.get('final',fixed)),'sola':_seam_metrics(sola_stages.get('final',sola))}},indent=2))
    (out/'report.md').write_text(f"# SOLA A/B replay\n\nInput: `{args.input}`\n\nCaptured blocks: {len(blocks)}; fade={fade} ({args.fade_ms} ms); search={search} ({args.search_ms} ms).\n\nNo model inference or real-device measurements were run. Blind-listening checklist: (1) randomize labels; (2) listen for clicks, pitch shifts and consonant smearing; (3) log preference without seeing condition.\n")
    return {'blocks':len(blocks),'join_stats':summary}


def run_full(args):
    """Run both production onnx_role arms with real model assets (CPU/ORT only)."""
    if not args.input or not args.model_dir or not args.native_lib_dir:
        raise ValueError('--mode full requires --input, --model-dir, and --native-lib-dir')
    sr,audio=_wav_read(args.input)
    if sr!=48000:
        n=int(round(len(audio)*48000/sr)); audio=np.interp(np.linspace(0,len(audio)-1,n),np.arange(len(audio)),audio).astype(np.float32)
    mod,p=_load_onnx_role(); fade=int(round(args.fade_ms*OUT_SR/1000)); search=int(round(args.search_ms*OUT_SR/1000))
    if fade+search>XF_OUT: raise ValueError('fade_len + search_len exceeds XF_OUT=4000')
    chunk=960
    def arm(sola):
        mod.reset(); mod.create(args.model_dir,args.native_lib_dir,use_qnn=False,files_dir=args.model_dir,gamma=True,denoise=False,eq=True)
        mod._STAGE_PROBE={k:[] for k in ('global_ola','gamma','eq','final')}
        records=[]
        if sola:
            old=mod._ROLE.block; prev=[None]
            def wrapped(blk,start16):
                raw=old(blk,start16); rms=float(np.sqrt(np.mean(raw.astype(np.float64)**2))) if len(raw) else 0
                if rms<args.silence_rms: prev[0]=None; records.append({'blk':mod._ROLE._sola_count if hasattr(mod._ROLE,'_sola_count') else len(records),'sola_offset':0,'max_offset':search-1,'correlation':0.0,'crossfade_len':fade,'join_kind':'silence'}); return raw
                if prev[0] is None: prev[0]=raw[-fade:].copy(); records.append({'blk':len(records),'sola_offset':0,'max_offset':search-1,'correlation':1.0,'crossfade_len':fade,'join_kind':'first'}); return raw
                d,c,k=sola_search(prev[0],raw,fade,search,corr_floor=args.corr_floor,silence_rms=args.silence_rms)
                out=raw.copy()
                if d: out[:-d]=raw[d:]; out[-d:]=0.0
                records.append({'blk':len(records),'sola_offset':d,'max_offset':search-1,'correlation':c,'crossfade_len':fade,'join_kind':k}); prev[0]=raw[-fade:].copy(); return out
            mod._ROLE.block=wrapped
        chunks=[]
        for i in range(0,len(audio),chunk):
            b=audio[i:i+chunk]
            data=mod.push(b.astype('<f4').tobytes())
            if data: chunks.append(np.frombuffer(data,dtype=np.float32).copy())
        tail=mod.flush()
        if tail: chunks.append(np.frombuffer(tail,dtype=np.float32).copy())
        result=np.concatenate(chunks) if chunks else np.zeros(0,np.float32)
        stages={k:(np.concatenate(v) if v else np.zeros(0,np.float32)) for k,v in mod._STAGE_PROBE.items()}
        mod.reset()
        return result,records,stages
    fixed,_,fixed_stages=arm(False); sola,records,sola_stages=arm(True)
    out=Path(args.out_dir);out.mkdir(parents=True,exist_ok=True);_wav_write(out/'fixed.wav',fixed);_wav_write(out/'sola.wav',sola)
    corr=[r['correlation'] for r in records]
    (out/'sola_params.json').write_text(json.dumps({'mode':'full','sample_rate':OUT_SR,'fade_ms':args.fade_ms,'fade_len':fade,'search_ms':args.search_ms,'search_len':search,'model_dir':args.model_dir,'native_lib_dir':args.native_lib_dir,'use_qnn':False,'onnx_role_path':str(p)},indent=2))
    (out/'join_stats.json').write_text(json.dumps({'boundaries':records,'summary':{'n':len(records),'mean_correlation':float(np.mean(corr)) if corr else 0,'p10_correlation':float(np.percentile(corr,10)) if corr else 0,'min_correlation':float(np.min(corr)) if corr else 0}},indent=2))
    (out/'seam_metrics.json').write_text(json.dumps({'global_ola':{'fixed':_seam_metrics(fixed_stages.get('global_ola',fixed)),'sola':_seam_metrics(sola_stages.get('global_ola',sola))},'final':{'fixed':_seam_metrics(fixed_stages.get('final',fixed)),'sola':_seam_metrics(sola_stages.get('final',sola))}},indent=2))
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
