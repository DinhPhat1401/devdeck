using System.Drawing.Drawing2D;
using System.Drawing.Imaging;

// Original vector geometry, encoded at build-time into a standard multi-resolution Windows icon.
internal static class BrandAsset {
    internal static void Write(string directory) {
        Directory.CreateDirectory(directory);
        int[] sizes=[16,24,32,48,64,128,256];
        var images=new List<byte[]>();
        foreach(int size in sizes) {
            using var bitmap=new Bitmap(size,size);
            using var graphics=Graphics.FromImage(bitmap);
            graphics.SmoothingMode=SmoothingMode.AntiAlias;graphics.ScaleTransform(size/256f,size/256f);
            using var background=new SolidBrush(Color.FromArgb(13,19,30));using var accent=new SolidBrush(Color.FromArgb(148,184,255));
            Fill(0,0,256,52,background);
            for(int row=0;row<2;row++)for(int column=0;column<2;column++)Fill(52+column*84,52+row*84,68,14,accent);
            using var memory=new MemoryStream();bitmap.Save(memory,ImageFormat.Png);images.Add(memory.ToArray());
            void Fill(float x,float y,float edge,float radius,Brush brush) {
                using var shape=new GraphicsPath();float diameter=radius*2;
                shape.AddArc(x,y,diameter,diameter,180,90);shape.AddArc(x+edge-diameter,y,diameter,diameter,270,90);
                shape.AddArc(x+edge-diameter,y+edge-diameter,diameter,diameter,0,90);shape.AddArc(x,y+edge-diameter,diameter,diameter,90,90);
                shape.CloseFigure();graphics.FillPath(brush,shape);
            }
        }
        using var output=File.Create(Path.Combine(directory,"devdeck.ico"));using var writer=new BinaryWriter(output);
        writer.Write((ushort)0);writer.Write((ushort)1);writer.Write((ushort)sizes.Length);int offset=6+16*sizes.Length;
        for(int index=0;index<sizes.Length;index++) {writer.Write((byte)(sizes[index]==256?0:sizes[index]));writer.Write((byte)(sizes[index]==256?0:sizes[index]));writer.Write((byte)0);writer.Write((byte)0);writer.Write((ushort)1);writer.Write((ushort)32);writer.Write(images[index].Length);writer.Write(offset);offset+=images[index].Length;}
        foreach(var bytes in images)writer.Write(bytes);
    }
}
